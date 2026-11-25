import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { I18nService } from '../../core/i18n/i18n.service';
import { Button } from '../../design-system/button/button';
import { BestScores, GamesApi, type GameWord, meaning, playSfx, shuffle, speakGerman, withArticle } from './game-kit';
import { GameFrame, type GamePhase } from './game-frame';

const ROUNDS = 8;

interface Letter {
  key: number;
  ch: string;
  used: boolean;
}

/** Buchstabensalat: rebuild the German word from its shuffled letters, with the meaning as a clue. */
@Component({
  selector: 'dp-game-scramble',
  imports: [GameFrame, Button],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './games.css',
  template: `
    <dp-game-frame
      [title]="i18n.t('games.scramble.title')"
      icon="puzzle"
      [phase]="phase()"
      [score]="score()"
      [best]="best()"
      [record]="record()"
      [summary]="i18n.t('games.scramble.summary', { ok: correct(), n: words.length })"
      (restart)="start()"
    >
      <ng-container gmStats>
        <span class="gm-stat">{{ round() + 1 }} / {{ words.length }}</span>
      </ng-container>

      @if (word(); as w) {
        <section class="gm-card">
          <div class="gm-bar"><i [style.width.%]="(round() / words.length) * 100"></i></div>
          <p class="gm-hint sc-clue">{{ clue(w) }}@if (w.article) { · <span lang="de">{{ w.article }} …</span> }</p>

          <div class="sc-answer" dir="ltr" lang="de" aria-live="polite" [class.is-ok]="result() === 'ok'" [class.is-bad]="result() === 'bad'">
            @for (slot of slots(); track $index) {
              @if (slot; as l) {
                <button type="button" class="sc-tile sc-tile--set" [disabled]="!!result()" (click)="remove($index)">{{ l.ch }}</button>
              } @else {
                <span class="sc-tile sc-tile--empty" aria-hidden="true"></span>
              }
            }
          </div>

          <div class="sc-pool" dir="ltr" lang="de">
            @for (l of letters(); track l.key) {
              <button type="button" class="sc-tile" [class.is-used]="l.used" [disabled]="l.used || !!result()" (click)="pick(l)">{{ l.ch }}</button>
            }
          </div>

          @if (!result()) {
            <div class="sc-actions">
              <button dpButton variant="ghost" icon="sparkles" [disabled]="hinted()" (click)="hint()">{{ i18n.t('games.hint') }}</button>
              <button dpButton variant="ghost" icon="undo" (click)="clear()">{{ i18n.t('games.scramble.clear') }}</button>
              <button dpButton variant="ghost" (click)="giveUp()">{{ i18n.t('games.skip') }}</button>
            </div>
          } @else {
            <p class="gm-feedback" [class.gm-feedback--ok]="result() === 'ok'" [class.gm-feedback--bad]="result() === 'bad'" aria-live="assertive">
              {{ result() === 'ok' ? i18n.t('games.correct') : i18n.t('games.answerWas') }}
              <span lang="de" dir="ltr">{{ full(w) }}</span>
            </p>
            <div class="sc-actions">
              <button dpButton size="lg" trailingIcon="arrow-right" (click)="nextRound()">{{ i18n.t('games.next') }}</button>
            </div>
          }
        </section>
      }
    </dp-game-frame>
  `,
  styles: `
    .sc-clue { font-size: 1.15rem; font-weight: 600; color: var(--ink); }
    .sc-answer, .sc-pool { display: flex; flex-wrap: wrap; justify-content: center; gap: 8px; }
    .sc-answer { min-height: 60px; margin-bottom: 18px; padding: 10px; border-radius: 18px; background: var(--surface-2); }
    .sc-answer.is-ok { background: var(--olive-soft); }
    .sc-answer.is-bad { background: var(--danger-soft); }
    .sc-tile {
      display: grid; place-items: center; width: 46px; height: 52px; border: 2px solid var(--line); border-radius: 12px;
      background: var(--surface); color: var(--ink); font: inherit; font-size: 1.4rem; font-weight: 800; cursor: pointer;
      transition: transform 100ms ease;
    }
    .sc-tile:hover:not(:disabled) { transform: translateY(-2px); border-color: var(--primary); }
    .sc-tile.is-used { opacity: 0.25; }
    .sc-tile--set { border-color: var(--primary); background: var(--primary-soft); }
    .sc-tile--empty { border-style: dashed; background: transparent; cursor: default; }
    .sc-actions { display: flex; flex-wrap: wrap; justify-content: center; gap: 10px; margin-top: 20px; }
    @media (max-width: 560px) { .sc-tile { width: 38px; height: 46px; font-size: 1.2rem; } }
    @media (prefers-reduced-motion: reduce) { .sc-tile { transition: none; } }
  `,
})
export class ScrambleGame {
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(GamesApi);
  private readonly scores = inject(BestScores);

  protected readonly phase = signal<GamePhase>('loading');
  protected words: GameWord[] = [];
  protected readonly round = signal(0);
  protected readonly word = signal<GameWord | null>(null);
  protected readonly letters = signal<Letter[]>([]);
  protected readonly slots = signal<(Letter | null)[]>([]);
  protected readonly hinted = signal(false);
  protected readonly result = signal<'ok' | 'bad' | null>(null);
  protected readonly score = signal(0);
  protected readonly correct = signal(0);
  protected readonly best = signal(this.scores.get('scramble'));
  protected readonly record = signal(false);

  protected readonly clue = (w: GameWord) => meaning(w, this.i18n.locale());
  protected readonly full = withArticle;

  constructor() {
    this.start();
  }

  start(): void {
    this.phase.set('loading');
    this.api.words('all', 40).subscribe({
      next: (words) => {
        this.words = shuffle(words.filter((w) => /^[\p{L}]{3,11}$/u.test(w.german))).slice(0, ROUNDS);
        if (this.words.length < 3) return this.phase.set('empty');
        this.score.set(0);
        this.correct.set(0);
        this.record.set(false);
        this.round.set(0);
        this.load();
        this.phase.set('playing');
      },
      error: () => this.phase.set('error'),
    });
  }

  private load(): void {
    const w = this.words[this.round()];
    const chars = [...w.german];
    let mixed = shuffle(chars);
    // Never show the word already solved.
    for (let i = 0; i < 5 && mixed.join('') === w.german; i++) mixed = shuffle(chars);
    this.word.set(w);
    this.letters.set(mixed.map((ch, key) => ({ key, ch, used: false })));
    this.slots.set(chars.map(() => null));
    this.hinted.set(false);
    this.result.set(null);
  }

  protected pick(l: Letter): void {
    playSfx('click');
    const slots = [...this.slots()];
    const at = slots.indexOf(null);
    if (at < 0) return;
    slots[at] = l;
    this.slots.set(slots);
    this.letters.update((ls) => ls.map((x) => (x.key === l.key ? { ...x, used: true } : x)));
    if (!slots.includes(null)) this.check();
  }

  protected remove(i: number): void {
    playSfx('flip');
    const l = this.slots()[i];
    if (!l) return;
    const slots = [...this.slots()];
    slots[i] = null;
    this.slots.set(slots);
    this.letters.update((ls) => ls.map((x) => (x.key === l.key ? { ...x, used: false } : x)));
  }

  protected clear(): void {
    playSfx('flip');
    this.slots.update((s) => s.map(() => null));
    this.letters.update((ls) => ls.map((x) => ({ ...x, used: false })));
  }

  /** Places the first letter correctly (and speaks the word). */
  protected hint(): void {
    playSfx('combo');
    const w = this.word();
    if (!w) return;
    this.clear();
    const first = this.letters().find((l) => l.ch === w.german[0]);
    if (first) this.pick(first);
    speakGerman(withArticle(w));
    this.hinted.set(true);
  }

  private check(): void {
    const w = this.word()!;
    const built = this.slots().map((l) => l!.ch).join('');
    if (built === w.german) {
      this.correct.update((n) => n + 1);
      this.score.update((s) => s + (this.hinted() ? 10 : 20));
      this.result.set('ok');
      playSfx('correct');
      speakGerman(withArticle(w));
    } else if (built.toLowerCase() === w.german.toLowerCase()) {
      this.result.set('ok'); // right letters, only the capital differs: count it, fewer points
      this.correct.update((n) => n + 1);
      this.score.update((s) => s + 10);
      playSfx('correct');
    } else {
      // Wrong order: give the letters back so the student can try again.
      playSfx('wrong');
      setTimeout(() => this.clear(), 450);
    }
  }

  protected giveUp(): void {
    playSfx('wrong');
    this.result.set('bad');
    const w = this.word();
    if (w) speakGerman(withArticle(w));
  }

  protected nextRound(): void {
    if (this.round() + 1 >= this.words.length) {
      this.record.set(this.scores.submit('scramble', this.score()));
      this.best.set(this.scores.get('scramble'));
      this.phase.set('over');
      playSfx('win');
      return;
    }
    this.round.update((r) => r + 1);
    this.load();
  }
}
