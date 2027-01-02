import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { tap } from 'rxjs';
import { ExerciseApi } from '../../core/api/apis';
import type { AnswerPayload, Exercise, ExerciseReview, Feedback } from '../../core/api/models';
import { I18nService } from '../../core/i18n/i18n.service';
import { Button } from '../../design-system/button/button';
import { EmptyState } from '../../design-system/empty-state/empty-state';
import { IllusCardsDone } from '../../design-system/illustrations/illustrations';
import { ProgressBar } from '../../design-system/progress/progress';
import { ToastService } from '../../design-system/toast/toast';
import { createLoader } from '../../shared/loader';
import { PageState } from '../../shared/page-state';
import { ExerciseFeedback } from './exercise/exercise-feedback';
import { ExercisePlayer } from './exercise/exercise-player';
import { PassageView } from './lesson/passage-view';

/** A round of due questions from finished lessons. A missed question is asked once more at the end. */
@Component({
  selector: 'dp-mixed-review',
  imports: [RouterLink, Button, EmptyState, IllusCardsDone, ProgressBar, PageState, ExerciseFeedback, ExercisePlayer, PassageView],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['./student.css'],
  styles: `
    .mix { display: grid; gap: 20px; max-width: 720px; width: 100%; margin-inline: auto; padding: 24px; }
    .mix__top { display: flex; align-items: center; gap: 14px; }
    .mix__bar { flex: 1; }
    .mix__actions { display: flex; flex-wrap: wrap; justify-content: center; gap: 12px; }
    .mix p { margin: 0; }
  `,
  template: `
    <div class="dp-container st-page">
      <header class="st-head">
        <div>
          <p class="dp-eyebrow">{{ i18n.t('nav.revision') }}</p>
          <h1 class="dp-h1">{{ i18n.t('mix.title') }}</h1>
          <p class="st-lede">{{ i18n.t('mix.lede') }}</p>
        </div>
      </header>
      <dp-page-state [loading]="state.loading()" [error]="state.error()" [hasData]="!!state.data()" (retry)="state.reload()">
        @if (current(); as ex) {
          <section class="dp-card mix">
            <div class="mix__top">
              <span class="dp-eyebrow">{{ i18n.t('lesson.question', { n: index() + 1, total: queue().length }) }}</span>
              <dp-progress-bar class="mix__bar" [value]="index()" [max]="queue().length" [height]="6" [label]="i18n.t('progress.label')" />
            </div>
            @if (ex.passage; as p) {
              <dp-passage [passage]="p" />
            }
            <dp-exercise-player [exercise]="ex" [attempt]="index()" [disabled]="!!feedback() || checking()" (answerChange)="answer.set($event)" />
            @if (feedback(); as fb) {
              <dp-exercise-feedback [feedback]="fb" />
              @if (repeated()) {
                <p class="dp-muted">{{ i18n.t('mix.again') }}</p>
              }
              <button dpButton trailingIcon="arrow-right" (click)="next()">{{ i18n.t('mix.next') }}</button>
            } @else {
              <button dpButton size="lg" icon="check" [disabled]="!answer()" [loading]="checking()" (click)="check()">
                {{ i18n.t('lesson.check') }}
              </button>
            }
          </section>
        } @else if (state.data()) {
          <section class="dp-card mix">
            @if (firstTries()) {
              <dp-empty-state [title]="i18n.t('mix.done.title')" [message]="i18n.t('mix.done.body', { ok: right(), n: firstTries() })">
                <dp-illus-cards-done dpEmptyArt />
                <div dpEmptyAction class="mix__actions">
                  <button dpButton (click)="state.reload()">{{ i18n.t('mix.more') }}</button>
                  <a dpButton variant="secondary" routerLink="/app/revision">{{ i18n.t('mix.back') }}</a>
                </div>
              </dp-empty-state>
            } @else {
              <dp-empty-state [title]="i18n.t('mix.empty.title')" [message]="i18n.t('mix.empty.body')">
                <dp-illus-cards-done dpEmptyArt />
                <a dpButton dpEmptyAction variant="secondary" routerLink="/app/path">{{ i18n.t('nav.path') }}</a>
              </dp-empty-state>
            }
          </section>
        }
      </dp-page-state>
    </div>
  `,
})
export class MixedReview {
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(ExerciseApi);
  private readonly toast = inject(ToastService);

  protected readonly queue = signal<Exercise[]>([]);
  protected readonly index = signal(0);
  protected readonly answer = signal<AnswerPayload | null>(null);
  protected readonly feedback = signal<Feedback | null>(null);
  protected readonly checking = signal(false);
  protected readonly repeated = signal(false);
  /** Questions of the round, without the repeats, and those answered right on the first try. */
  protected readonly firstTries = signal(0);
  protected readonly right = signal(0);
  protected readonly current = computed(() => this.queue()[this.index()] ?? null);

  protected readonly state = createLoader<ExerciseReview>(() =>
    this.api.review().pipe(
      tap((r) => {
        this.queue.set(r.exercises);
        this.firstTries.set(r.exercises.length);
        this.index.set(0);
        this.right.set(0);
        this.clear();
      }),
    ),
  );

  protected check(): void {
    const ex = this.current();
    const answer = this.answer();
    if (!ex || !answer || this.checking()) return;
    this.checking.set(true);
    this.api.submit(ex.id, answer).subscribe({
      next: (fb) => {
        this.checking.set(false);
        this.feedback.set(fb);
        if (this.index() >= this.firstTries()) return;
        if (fb.correct) this.right.update((n) => n + 1);
        else if (fb.result !== 'PENDING_REVIEW') {
          this.queue.update((q) => [...q, ex]);
          this.repeated.set(true);
        }
      },
      error: () => {
        this.checking.set(false);
        this.toast.error(this.i18n.t('error.genericBody'));
      },
    });
  }

  protected next(): void {
    this.clear();
    this.index.update((i) => i + 1);
  }

  private clear(): void {
    this.answer.set(null);
    this.feedback.set(null);
    this.repeated.set(false);
  }
}
