import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { I18nService } from '../../core/i18n/i18n.service';
import { Icon } from '../../design-system/icon/icon';
import { BestScores, GamesApi, meaning, playSfx, shuffle, speakGerman, withArticle } from './game-kit';
import { GameFrame, type GamePhase } from './game-frame';

interface Tile {
  key: number;
  pair: string;
  text: string;
  german: boolean;
  open: boolean;
  done: boolean;
}
const PAIRS = 6;

/** Memory: turn two cards at a time and match each German word with its meaning. */
@Component({
  selector: 'dp-game-memory',
  imports: [GameFrame, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './games.css',
  template: `
    <dp-game-frame
      [title]="i18n.t('games.memory.title')"
      icon="layers"
      [phase]="phase()"
      [score]="score()"
      [best]="best()"
      [record]="record()"
      [summary]="i18n.t('games.memory.summary', { moves: moves(), s: seconds() })"
      (restart)="start()"
    >
      <ng-container gmStats>
        <span class="gm-stat"><dp-icon name="rotate-ccw" [size]="16" />{{ moves() }}</span>
        <span class="gm-stat"><dp-icon name="timer" [size]="16" />{{ seconds() }}s</span>
      </ng-container>

      <p class="gm-hint">{{ i18n.t('games.memory.how') }}</p>
      <div class="mm-grid">
        @for (t of tiles(); track t.key) {
          <button
            type="button"
            class="mm-tile"
            [class.is-open]="t.open || t.done"
            [class.is-done]="t.done"
            [class.is-de]="t.german"
            [disabled]="t.done"
            [attr.aria-label]="t.open || t.done ? t.text : i18n.t('games.memory.hidden')"
            (click)="flip(t)"
          >
            <span class="mm-face mm-back" aria-hidden="true">?</span>
            <span class="mm-face mm-front" [attr.lang]="t.german ? 'de' : null">{{ t.text }}</span>
          </button>
        }
      </div>
    </dp-game-frame>
  `,
  styles: `
    .mm-grid {
      display: grid;
      grid-template-columns: repeat(4, 1fr);
      gap: 12px;
    }
    @media (max-width: 560px) { .mm-grid { grid-template-columns: repeat(3, 1fr); gap: 8px; } }
    .mm-tile {
      position: relative;
      aspect-ratio: 4 / 3;
      padding: 0;
      border: none;
      background: none;
      cursor: pointer;
      perspective: 900px;
      font: inherit;
      transition: transform var(--dur-fast) var(--ease-spring);
    }
    .mm-tile:hover:not(:disabled) {
      transform: translateY(-3px) scale(1.02);
    }
    .mm-tile:active:not(:disabled) {
      transform: translateY(1px) scale(0.98);
    }
    .mm-face {
      position: absolute;
      inset: 0;
      display: grid;
      place-items: center;
      padding: 10px;
      border-radius: 18px;
      backface-visibility: hidden;
      transition: transform 380ms cubic-bezier(0.34, 1.56, 0.64, 1), box-shadow 200ms ease;
      font-weight: 750;
      text-align: center;
      overflow-wrap: anywhere;
      font-size: clamp(0.85rem, 2.5vw, 1.1rem);
    }
    .mm-back {
      background:
        radial-gradient(circle at 50% 50%, rgba(255, 255, 255, 0.25) 0%, transparent 60%),
        linear-gradient(135deg, #6366f1, #8b5cf6 60%, #ec4899);
      color: #ffffff;
      font-size: 2rem;
      font-weight: 900;
      box-shadow:
        0 6px 0 #4338ca,
        0 10px 20px -4px rgba(99, 102, 241, 0.4);
      border: 1px solid rgba(255, 255, 255, 0.25);
    }
    .mm-front {
      transform: rotateY(180deg);
      background: var(--surface);
      border: 2px solid var(--line-strong);
      color: var(--ink);
      box-shadow:
        0 4px 0 var(--line-strong),
        0 8px 16px -4px rgba(0, 0, 0, 0.08);
    }
    .mm-tile.is-de .mm-front {
      border-color: rgba(99, 102, 241, 0.6);
      box-shadow: 0 4px 0 #4f46e5, 0 8px 16px -4px rgba(99, 102, 241, 0.2);
    }
    .mm-tile.is-open .mm-back { transform: rotateY(180deg); }
    .mm-tile.is-open .mm-front { transform: rotateY(360deg); }
    .mm-tile.is-done .mm-front {
      background: linear-gradient(135deg, rgba(16, 185, 129, 0.15), rgba(16, 185, 129, 0.08));
      border-color: #10b981;
      color: #065f46;
      box-shadow: 0 4px 0 #059669, 0 0 16px rgba(16, 185, 129, 0.3);
      cursor: default;
    }
    :host-context([data-theme='dark']) .mm-tile.is-done .mm-front {
      color: #34d399;
    }
    .mm-tile:focus-visible { outline: none; box-shadow: var(--focus-ring); border-radius: 18px; }
    @media (prefers-reduced-motion: reduce) { .mm-face { transition: none; } }
  `,
})
export class MemoryGame {
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(GamesApi);
  private readonly scores = inject(BestScores);

  protected readonly phase = signal<GamePhase>('loading');
  protected readonly tiles = signal<Tile[]>([]);
  protected readonly moves = signal(0);
  protected readonly seconds = signal(0);
  protected readonly score = signal(0);
  protected readonly best = signal(this.scores.get('memory'));
  protected readonly record = signal(false);
  private open: Tile[] = [];
  private busy = false;
  private timer: ReturnType<typeof setInterval> | undefined;
  private hide: ReturnType<typeof setTimeout> | undefined;

  constructor() {
    inject(DestroyRef).onDestroy(() => this.stop());
    this.start();
  }

  start(): void {
    this.stop();
    this.phase.set('loading');
    this.api.words('all', 30).subscribe({
      next: (words) => {
        // One card per distinct meaning, so two cards never look like the same answer.
        const seen = new Set<string>();
        const chosen = shuffle(words).filter((w) => {
          const m = meaning(w, this.i18n.locale()).toLowerCase();
          if (seen.has(m) || seen.has(w.german.toLowerCase())) return false;
          seen.add(m);
          seen.add(w.german.toLowerCase());
          return true;
        }).slice(0, PAIRS);
        if (chosen.length < 3) return this.phase.set('empty');
        let key = 0;
        const tiles = chosen.flatMap((w) => [
          { key: key++, pair: w.id, text: withArticle(w), german: true, open: false, done: false },
          { key: key++, pair: w.id, text: meaning(w, this.i18n.locale()), german: false, open: false, done: false },
        ]);
        this.tiles.set(shuffle(tiles));
        this.open = [];
        this.busy = false;
        this.moves.set(0);
        this.seconds.set(0);
        this.score.set(0);
        this.record.set(false);
        this.phase.set('playing');
        this.timer = setInterval(() => this.seconds.update((s) => s + 1), 1000);
      },
      error: () => this.phase.set('error'),
    });
  }

  protected flip(t: Tile): void {
    if (this.busy || t.open || t.done) return;
    playSfx('flip');
    if (t.german) speakGerman(t.text);
    this.update(t.key, { open: true });
    this.open.push(t);
    if (this.open.length < 2) return;
    this.moves.update((m) => m + 1);
    const [a, b] = this.open;
    this.open = [];
    if (a.pair === b.pair) {
      playSfx('correct');
      this.update(a.key, { done: true });
      this.update(b.key, { done: true });
      if (this.tiles().every((x) => x.done)) this.finish();
    } else {
      playSfx('wrong');
      this.busy = true;
      this.hide = setTimeout(() => {
        this.update(a.key, { open: false });
        this.update(b.key, { open: false });
        this.busy = false;
      }, 900);
    }
  }

  private update(key: number, patch: Partial<Tile>): void {
    this.tiles.update((list) => list.map((x) => (x.key === key ? { ...x, ...patch } : x)));
  }

  private finish(): void {
    this.stop();
    playSfx('win');
    const pairs = this.tiles().length / 2;
    // A perfect game (one move per pair) is worth the most; extra moves and time cost points.
    this.score.set(Math.max(50, pairs * 100 - (this.moves() - pairs) * 15 - this.seconds() * 2));
    this.record.set(this.scores.submit('memory', this.score()));
    this.best.set(this.scores.get('memory'));
    setTimeout(() => this.phase.set('over'), 700);
  }

  private stop(): void {
    clearInterval(this.timer);
    clearTimeout(this.hide);
  }
}
