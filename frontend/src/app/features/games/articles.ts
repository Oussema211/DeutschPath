import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { I18nService } from '../../core/i18n/i18n.service';
import { Icon } from '../../design-system/icon/icon';
import { BestScores, GamesApi, type GameWord, meaning, playSfx, shuffle } from './game-kit';
import { GameFrame, type GamePhase } from './game-frame';

type Article = 'der' | 'die' | 'das';
const SECONDS = 60;

/** Der, die, das? Pick the right article for as many nouns as possible in 60 seconds. */
@Component({
  selector: 'dp-game-articles',
  imports: [GameFrame, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './games.css',
  host: { '(document:keydown)': 'onKey($event)' },
  template: `
    <dp-game-frame
      [title]="i18n.t('games.articles.title')"
      icon="target"
      [phase]="phase()"
      [score]="score()"
      [best]="best()"
      [record]="record()"
      [summary]="i18n.t('games.articles.summary', { ok: correct(), n: answered() })"
      (restart)="start()"
    >
      <ng-container gmStats>
        @if (combo() >= 3) {
          <span class="gm-stat gm-stat--hot"><dp-icon name="flame" [size]="16" />×{{ combo() }}</span>
        }
        <span class="gm-stat"><dp-icon name="timer" [size]="16" />{{ left() }}s</span>
      </ng-container>

      @if (word(); as w) {
        <section class="gm-card">
          <div class="gm-bar" [class.gm-bar--low]="left() <= 10"><i [style.width.%]="(left() / total) * 100"></i></div>
          <p class="gm-word" lang="de">{{ w.german }}</p>
          <p class="gm-hint">{{ hint(w) }}</p>
          <div class="gm-choices ga-choices">
            @for (a of articles; track a; let i = $index) {
              <button
                type="button"
                class="gm-choice ga-{{ a }}"
                [class.is-ok]="flash() && a === w.article"
                [class.is-bad]="flash() === 'bad' && a === picked() && a !== w.article"
                [disabled]="!!flash()"
                (click)="answer(a)"
              >
                <span lang="de">{{ a }}</span><kbd>{{ i + 1 }}</kbd>
              </button>
            }
          </div>
          <p class="gm-feedback" [class.gm-feedback--ok]="flash() === 'ok'" [class.gm-feedback--bad]="flash() === 'bad'" aria-live="assertive">
            @if (flash() === 'ok') { {{ i18n.t('games.correct') }} }
            @if (flash() === 'bad') { <span lang="de">{{ w.article }} {{ w.german }}</span> }
          </p>
        </section>
      }

      <div gmReview>
        @if (missed().length) {
          <div class="gm-review">
            <h3>{{ i18n.t('games.toReview') }}</h3>
            <ul>
              @for (m of missed(); track m.id) {
                <li><span lang="de"><strong>{{ m.article }}</strong> {{ m.german }}</span><span>{{ hint(m) }}</span></li>
              }
            </ul>
          </div>
        }
      </div>
    </dp-game-frame>
  `,
  styles: `
    .ga-choices { grid-template-columns: repeat(3, 1fr); }
    .ga-choices .gm-choice { min-height: 84px; font-size: 1.6rem; }
    /* Classic gender colours used in German classrooms. */
    .ga-der { border-color: color-mix(in srgb, #2f6fec 45%, var(--line)); }
    .ga-die { border-color: color-mix(in srgb, #e0475b 45%, var(--line)); }
    .ga-das { border-color: color-mix(in srgb, #23a26d 45%, var(--line)); }
    .ga-der span { color: #2f6fec; }
    .ga-die span { color: #e0475b; }
    .ga-das span { color: #23a26d; }
  `,
})
export class ArticlesGame {
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(GamesApi);
  private readonly scores = inject(BestScores);
  protected readonly articles: Article[] = ['der', 'die', 'das'];
  protected readonly total = SECONDS;

  protected readonly phase = signal<GamePhase>('loading');
  private pool: GameWord[] = [];
  private queue: GameWord[] = [];
  protected readonly word = signal<GameWord | null>(null);
  protected readonly score = signal(0);
  protected readonly combo = signal(0);
  protected readonly correct = signal(0);
  protected readonly answered = signal(0);
  protected readonly left = signal(SECONDS);
  protected readonly flash = signal<'ok' | 'bad' | null>(null);
  protected readonly picked = signal<Article | null>(null);
  protected readonly missed = signal<GameWord[]>([]);
  protected readonly best = signal(this.scores.get('articles'));
  protected readonly record = signal(false);
  private timer: ReturnType<typeof setInterval> | undefined;
  private next: ReturnType<typeof setTimeout> | undefined;

  protected readonly hint = (w: GameWord) => meaning(w, this.i18n.locale());
  protected readonly running = computed(() => this.phase() === 'playing');

  constructor() {
    inject(DestroyRef).onDestroy(() => this.stop());
    this.start();
  }

  start(): void {
    this.stop();
    this.phase.set('loading');
    this.api.words('nouns', 60).subscribe({
      next: (words) => {
        this.pool = words.filter((w) => w.article);
        if (this.pool.length < 4) return this.phase.set('empty');
        this.queue = shuffle(this.pool);
        this.score.set(0);
        this.combo.set(0);
        this.correct.set(0);
        this.answered.set(0);
        this.missed.set([]);
        this.record.set(false);
        this.left.set(SECONDS);
        this.flash.set(null);
        this.advance();
        this.phase.set('playing');
        this.timer = setInterval(() => {
          this.left.update((s) => s - 1);
          if (this.left() <= 0) this.finish();
        }, 1000);
      },
      error: () => this.phase.set('error'),
    });
  }

  private advance(): void {
    if (!this.queue.length) this.queue = shuffle(this.pool);
    this.word.set(this.queue.shift()!);
    this.flash.set(null);
    this.picked.set(null);
  }

  protected answer(a: Article): void {
    const w = this.word();
    if (!w || this.flash() || !this.running()) return;
    this.picked.set(a);
    this.answered.update((n) => n + 1);
    if (a === w.article) {
      this.combo.update((c) => c + 1);
      this.correct.update((n) => n + 1);
      this.score.update((s) => s + 10 + Math.min(this.combo() - 1, 10) * 2);
      this.flash.set('ok');
      if (this.combo() >= 3) playSfx('combo');
      else playSfx('correct');
      this.next = setTimeout(() => this.advance(), 350);
    } else {
      this.combo.set(0);
      this.flash.set('bad');
      playSfx('wrong');
      if (!this.missed().some((m) => m.id === w.id)) this.missed.update((m) => [...m, w]);
      this.next = setTimeout(() => this.advance(), 1300);
    }
  }

  protected onKey(e: KeyboardEvent): void {
    const i = ['1', '2', '3'].indexOf(e.key);
    if (i >= 0 && this.running()) this.answer(this.articles[i]);
  }

  private finish(): void {
    this.stop();
    this.record.set(this.scores.submit('articles', this.score()));
    this.best.set(this.scores.get('articles'));
    this.phase.set('over');
    if (this.record() || this.score() > 50) playSfx('win');
  }

  private stop(): void {
    clearInterval(this.timer);
    clearTimeout(this.next);
  }
}
