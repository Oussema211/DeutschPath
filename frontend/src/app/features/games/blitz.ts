import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { I18nService } from '../../core/i18n/i18n.service';
import { Icon } from '../../design-system/icon/icon';
import { BestScores, GamesApi, type GameWord, meaning, playSfx, shuffle, speakGerman, withArticle } from './game-kit';
import { GameFrame, type GamePhase } from './game-frame';

const ROUNDS = 10;
const SECONDS = 8;

interface Question {
  word: GameWord;
  options: string[];
  answer: string;
}

/** Blitz: 10 German words, pick the meaning among 4. The faster, the more points. */
@Component({
  selector: 'dp-game-blitz',
  imports: [GameFrame, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './games.css',
  host: { '(document:keydown)': 'onKey($event)' },
  template: `
    <dp-game-frame
      [title]="i18n.t('games.blitz.title')"
      icon="zap"
      [phase]="phase()"
      [score]="score()"
      [best]="best()"
      [record]="record()"
      [summary]="i18n.t('games.blitz.summary', { ok: correct(), n: questions.length })"
      (restart)="start()"
    >
      <ng-container gmStats>
        @if (streak() >= 3) {
          <span class="gm-stat gm-stat--hot"><dp-icon name="flame" [size]="16" />×{{ streak() }}</span>
        }
        <span class="gm-stat">{{ index() + 1 }} / {{ questions.length }}</span>
      </ng-container>

      @if (question(); as q) {
        <section class="gm-card">
          <div class="gm-bar" [class.gm-bar--low]="left() <= 3"><i [style.width.%]="(left() / limit) * 100"></i></div>
          <p class="gm-word" lang="de">{{ label(q.word) }}</p>
          <p class="gm-hint">{{ i18n.t('games.blitz.how') }}</p>
          <div class="gm-choices bz-choices">
            @for (o of q.options; track o; let i = $index) {
              <button
                type="button"
                class="gm-choice"
                [class.is-ok]="picked() !== null && o === q.answer"
                [class.is-bad]="picked() === o && o !== q.answer"
                [disabled]="picked() !== null"
                (click)="answer(o)"
              >
                {{ o }}<kbd>{{ i + 1 }}</kbd>
              </button>
            }
          </div>
          <p class="gm-feedback" [class.gm-feedback--ok]="gain() > 0" [class.gm-feedback--bad]="picked() !== null && gain() === 0" aria-live="assertive">
            @if (picked() !== null) {
              {{ gain() > 0 ? '+' + gain() : (picked() === '' ? i18n.t('games.blitz.tooSlow') : i18n.t('games.wrong')) }}
            }
          </p>
        </section>
      }
    </dp-game-frame>
  `,
  styles: `
    .bz-choices { grid-template-columns: repeat(2, 1fr); }
    @media (max-width: 560px) { .bz-choices { grid-template-columns: 1fr; } }
  `,
})
export class BlitzGame {
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(GamesApi);
  private readonly scores = inject(BestScores);
  protected readonly limit = SECONDS;

  protected readonly phase = signal<GamePhase>('loading');
  protected questions: Question[] = [];
  protected readonly index = signal(0);
  protected readonly question = signal<Question | null>(null);
  protected readonly left = signal(SECONDS);
  protected readonly picked = signal<string | null>(null);
  protected readonly gain = signal(0);
  protected readonly score = signal(0);
  protected readonly correct = signal(0);
  protected readonly streak = signal(0);
  protected readonly best = signal(this.scores.get('blitz'));
  protected readonly record = signal(false);
  private started = 0;
  private tick: ReturnType<typeof setInterval> | undefined;
  private next: ReturnType<typeof setTimeout> | undefined;

  protected readonly label = withArticle;

  constructor() {
    inject(DestroyRef).onDestroy(() => this.stop());
    this.start();
  }

  start(): void {
    this.stop();
    this.phase.set('loading');
    this.api.words('all', 50).subscribe({
      next: (words) => {
        const loc = this.i18n.locale();
        const meanings = [...new Set(words.map((w) => meaning(w, loc)))];
        if (meanings.length < 4) return this.phase.set('empty');
        const used = new Set<string>();
        this.questions = shuffle(words)
          .filter((w) => {
            const m = meaning(w, loc);
            if (used.has(m)) return false;
            used.add(m);
            return true;
          })
          .slice(0, ROUNDS)
          .map((w) => {
            const answer = meaning(w, loc);
            const wrong = shuffle(meanings.filter((m) => m !== answer)).slice(0, 3);
            return { word: w, answer, options: shuffle([answer, ...wrong]) };
          });
        this.score.set(0);
        this.correct.set(0);
        this.streak.set(0);
        this.record.set(false);
        this.index.set(0);
        this.phase.set('playing');
        this.ask();
      },
      error: () => this.phase.set('error'),
    });
  }

  private ask(): void {
    const q = this.questions[this.index()];
    this.question.set(q);
    this.picked.set(null);
    this.gain.set(0);
    this.left.set(SECONDS);
    this.started = performance.now();
    clearInterval(this.tick);
    this.tick = setInterval(() => {
      const left = Math.max(0, SECONDS - (performance.now() - this.started) / 1000);
      this.left.set(Math.round(left * 10) / 10);
      if (left <= 0) this.answer(''); // time is up
    }, 100);
  }

  protected answer(option: string): void {
    const q = this.question();
    if (!q || this.picked() !== null) return;
    clearInterval(this.tick);
    this.picked.set(option);
    speakGerman(withArticle(q.word));
    if (option === q.answer) {
      this.streak.update((s) => s + 1);
      this.correct.update((n) => n + 1);
      const points = 50 + Math.round(this.left() * 10) + Math.min(this.streak() - 1, 5) * 10;
      this.gain.set(points);
      this.score.update((s) => s + points);
      if (this.streak() >= 3) playSfx('combo');
      else playSfx('correct');
    } else {
      this.streak.set(0);
      playSfx('wrong');
    }
    this.next = setTimeout(() => this.advance(), option === q.answer ? 900 : 1700);
  }

  private advance(): void {
    if (this.index() + 1 >= this.questions.length) {
      this.stop();
      this.record.set(this.scores.submit('blitz', this.score()));
      this.best.set(this.scores.get('blitz'));
      this.phase.set('over');
      if (this.record() || this.score() > 200) playSfx('win');
      return;
    }
    this.index.update((i) => i + 1);
    this.ask();
  }

  protected onKey(e: KeyboardEvent): void {
    const q = this.question();
    const i = ['1', '2', '3', '4'].indexOf(e.key);
    if (q && i >= 0 && i < q.options.length && this.phase() === 'playing') this.answer(q.options[i]);
  }

  private stop(): void {
    clearInterval(this.tick);
    clearTimeout(this.next);
  }
}
