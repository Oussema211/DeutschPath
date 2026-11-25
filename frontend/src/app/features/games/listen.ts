import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, inject, signal, viewChild } from '@angular/core';
import { I18nService } from '../../core/i18n/i18n.service';
import { Button } from '../../design-system/button/button';
import { Icon } from '../../design-system/icon/icon';
import { BestScores, GamesApi, type GameWord, canSpeak, meaning, playSfx, sameWord, shuffle, speakGerman, withArticle } from './game-kit';
import { GameFrame, type GamePhase } from './game-frame';

const ROUNDS = 10;

/** Hör zu! Listen to a German word and type it. Hints cost points. */
@Component({
  selector: 'dp-game-listen',
  imports: [GameFrame, Icon, Button],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './games.css',
  template: `
    <dp-game-frame
      [title]="i18n.t('games.listen.title')"
      icon="ear"
      [phase]="phase()"
      [score]="score()"
      [best]="best()"
      [record]="record()"
      [summary]="i18n.t('games.listen.summary', { ok: correct(), n: rounds() })"
      (restart)="start()"
    >
      <ng-container gmStats>
        <span class="gm-stat">{{ round() + 1 }} / {{ rounds() }}</span>
      </ng-container>

      @if (word(); as w) {
        <section class="gm-card">
          <div class="gm-bar"><i [style.width.%]="(round() / rounds()) * 100"></i></div>
          @if (voice) {
            <div class="hz-play">
              <button type="button" class="hz-big" (click)="play()" [attr.aria-label]="i18n.t('games.listen.play')">
                <dp-icon name="volume" [size]="40" />
              </button>
              <button type="button" class="hz-slow" (click)="play(0.6)">{{ i18n.t('games.listen.slow') }}</button>
            </div>
          } @else {
            <p class="gm-hint">{{ i18n.t('games.listen.noVoice') }}</p>
            <p class="gm-word hz-clue">{{ hintText(w) }}</p>
          }
          @if (voice && hints() > 0) {
            <p class="gm-hint">{{ hintText(w) }}@if (hints() > 1) { · <span lang="de" dir="ltr">{{ w.german.slice(0, hints() - 1) }}…</span> }</p>
          }
          <form class="hz-form" (submit)="$event.preventDefault(); check()">
            <input
              #box
              class="dp-input hz-input"
              lang="de"
              dir="ltr"
              autocomplete="off"
              autocapitalize="off"
              spellcheck="false"
              [attr.aria-label]="i18n.t('games.listen.type')"
              [placeholder]="i18n.t('games.listen.type')"
              [value]="typed()"
              [disabled]="!!result()"
              (input)="typed.set($any($event.target).value)"
            />
            <div class="hz-keys" role="group" [attr.aria-label]="i18n.t('games.listen.letters')">
              @for (k of keys; track k) {
                <button type="button" class="hz-key" [disabled]="!!result()" (click)="insert(k)">{{ k }}</button>
              }
            </div>
            @if (!result()) {
              <div class="hz-actions">
                <button dpButton type="submit" size="lg" variant="accent" [disabled]="!typed().trim()">{{ i18n.t('games.check') }}</button>
                <button dpButton type="button" variant="ghost" icon="sparkles" [disabled]="hints() >= 3" (click)="hint()">{{ i18n.t('games.hint') }}</button>
                <button dpButton type="button" variant="ghost" (click)="reveal()">{{ i18n.t('games.skip') }}</button>
              </div>
            } @else {
              <p class="gm-feedback" [class.gm-feedback--ok]="result() === 'ok'" [class.gm-feedback--bad]="result() === 'bad'" aria-live="assertive">
                @if (result() === 'ok') { {{ i18n.t('games.correct') }} }
                @else { {{ i18n.t('games.answerWas') }} }
                <span lang="de" dir="ltr">{{ full(w) }}</span> · {{ hintText(w) }}
              </p>
              <div class="hz-actions">
                <button dpButton type="button" size="lg" trailingIcon="arrow-right" (click)="nextRound()">{{ i18n.t('games.next') }}</button>
              </div>
            }
          </form>
        </section>
      }
    </dp-game-frame>
  `,
  styles: `
    .hz-play { display: flex; flex-direction: column; align-items: center; gap: 10px; margin: 8px 0 20px; }
    .hz-big {
      display: grid; place-items: center; width: 108px; height: 108px; border: none; border-radius: 999px;
      background: linear-gradient(135deg, var(--primary), var(--violet)); color: #fff; cursor: pointer;
      box-shadow: 0 14px 36px color-mix(in srgb, var(--primary) 35%, transparent);
    }
    .hz-big:active { transform: scale(0.96); }
    .hz-slow { border: none; background: none; color: var(--primary); font: inherit; font-weight: 700; cursor: pointer; }
    .hz-clue { font-size: clamp(1.6rem, 5vw, 2.2rem); }
    .hz-form { display: grid; gap: 14px; max-width: 460px; margin: 0 auto; }
    .hz-input { font-size: 1.4rem; text-align: center; height: 60px; }
    .hz-keys { display: flex; justify-content: center; gap: 8px; }
    .hz-key {
      min-width: 48px; height: 44px; border: 1px solid var(--line); border-radius: 12px;
      background: var(--surface-2); color: var(--ink); font: inherit; font-size: 1.15rem; font-weight: 700; cursor: pointer;
    }
    .hz-actions { display: flex; flex-wrap: wrap; justify-content: center; gap: 10px; }
  `,
})
export class ListenGame {
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(GamesApi);
  private readonly scores = inject(BestScores);
  private readonly box = viewChild<ElementRef<HTMLInputElement>>('box');
  protected readonly rounds = signal(ROUNDS);
  protected readonly keys = ['ä', 'ö', 'ü', 'ß'];
  protected readonly voice = canSpeak();

  protected readonly phase = signal<GamePhase>('loading');
  private words: GameWord[] = [];
  protected readonly round = signal(0);
  protected readonly word = signal<GameWord | null>(null);
  protected readonly typed = signal('');
  protected readonly hints = signal(0);
  protected readonly result = signal<'ok' | 'bad' | null>(null);
  protected readonly score = signal(0);
  protected readonly correct = signal(0);
  protected readonly best = signal(this.scores.get('listen'));
  protected readonly record = signal(false);

  protected readonly hintText = (w: GameWord) => meaning(w, this.i18n.locale());
  protected readonly full = withArticle;

  constructor() {
    inject(DestroyRef).onDestroy(() => canSpeak() && speechSynthesis.cancel());
    this.start();
  }

  start(): void {
    this.phase.set('loading');
    this.api.words('all', 40).subscribe({
      next: (words) => {
        // Single words only (no phrases) and not too long to type.
        this.words = shuffle(words.filter((w) => !/\s/.test(w.german) && w.german.length <= 14)).slice(0, ROUNDS);
        if (this.words.length < 3) return this.phase.set('empty');
        this.rounds.set(this.words.length);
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
    this.word.set(this.words[this.round()]);
    this.typed.set('');
    this.hints.set(0);
    this.result.set(null);
    setTimeout(() => {
      this.play();
      this.box()?.nativeElement.focus();
    }, 250);
  }

  protected play(rate = 0.85): void {
    const w = this.word();
    if (w) speakGerman(withArticle(w), rate);
  }

  protected insert(k: string): void {
    playSfx('click');
    const el = this.box()?.nativeElement;
    const v = this.typed();
    const at = el?.selectionStart ?? v.length;
    this.typed.set(v.slice(0, at) + k + v.slice(el?.selectionEnd ?? at));
    queueMicrotask(() => {
      el?.focus();
      el?.setSelectionRange(at + 1, at + 1);
    });
  }

  protected hint(): void {
    playSfx('flip');
    this.hints.update((h) => Math.min(3, h + 1));
  }

  protected check(): void {
    const w = this.word();
    if (!w || this.result() || !this.typed().trim()) return;
    if (sameWord(this.typed(), w)) {
      this.correct.update((n) => n + 1);
      this.score.update((s) => s + Math.max(4, 15 - this.hints() * 4));
      this.result.set('ok');
      playSfx('correct');
    } else {
      this.result.set('bad');
      playSfx('wrong');
    }
    this.play();
  }

  protected reveal(): void {
    this.result.set('bad');
    playSfx('wrong');
    this.play();
  }

  protected nextRound(): void {
    if (this.round() + 1 >= this.words.length) {
      this.record.set(this.scores.submit('listen', this.score()));
      this.best.set(this.scores.get('listen'));
      this.phase.set('over');
      playSfx('win');
      return;
    }
    this.round.update((r) => r + 1);
    this.load();
  }
}
