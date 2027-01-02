import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  input,
  signal,
} from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { CurriculumApi, ExerciseApi, TutorApi } from '../../../core/api/apis';
import { toApiError } from '../../../core/api/api-error';
import type {
  AnswerPayload,
  AssessmentResult,
  AssessmentView,
  Exercise,
  Feedback,
  LessonDetail,
  Passage,
  Resource,
} from '../../../core/api/models';
import { I18nService } from '../../../core/i18n/i18n.service';
import { Badge, LevelBadge } from '../../../design-system/badge/badge';
import { Button } from '../../../design-system/button/button';
import { EmptyState } from '../../../design-system/empty-state/empty-state';
import { Icon } from '../../../design-system/icon/icon';
import { IllusCardsDone } from '../../../design-system/illustrations/illustrations';
import { LessonStateIndicator } from '../../../design-system/lesson-state/lesson-state';
import { ProgressBar, ProgressRing } from '../../../design-system/progress/progress';
import { Stepper, type StepItem } from '../../../design-system/stepper/stepper';
import { ToastService } from '../../../design-system/toast/toast';
import { createLoader } from '../../../shared/loader';
import { MarkdownPipe } from '../../../shared/markdown';
import { PageState } from '../../../shared/page-state';
import { ExerciseFeedback } from '../exercise/exercise-feedback';
import { ExercisePlayer } from '../exercise/exercise-player';
import { LessonWords } from './lesson-words';
import { MediaPlayer } from './media-player';
import { PassageView } from './passage-view';

type StepId = 'learn' | 'practice' | 'check';

/** Smooth scrolling only when the user has not asked for reduced motion. */
function scrollToTop(): void {
  const reduce = globalThis.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
  globalThis.scrollTo?.({ top: 0, behavior: reduce ? 'auto' : 'smooth' });
}

@Component({
  selector: 'dp-lesson-page',
  imports: [
    RouterLink,
    Badge,
    LevelBadge,
    Button,
    EmptyState,
    Icon,
    IllusCardsDone,
    LessonStateIndicator,
    ProgressBar,
    ProgressRing,
    Stepper,
    MarkdownPipe,
    PageState,
    ExercisePlayer,
    ExerciseFeedback,
    MediaPlayer,
    LessonWords,
    PassageView,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './lesson-page.html',
  styleUrls: ['../student.css', './lesson-page.css'],
})
export class LessonPage {
  readonly id = input.required<string>();

  protected readonly i18n = inject(I18nService);
  private readonly curriculum = inject(CurriculumApi);
  private readonly exercisesApi = inject(ExerciseApi);
  private readonly tutorApi = inject(TutorApi);
  protected readonly openingTutor = signal(false);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);

  protected readonly lesson = createLoader<LessonDetail>(() => this.curriculum.lesson(this.id()), {
    immediate: false,
  });
  protected readonly step = signal<StepId>('learn');

  // Practice
  protected readonly practice = signal<Exercise[] | null>(null);
  protected readonly practiceError = signal(false);
  protected readonly practiceIndex = signal(0);
  protected readonly practiceAnswer = signal<AnswerPayload | null>(null);
  protected readonly practiceFeedback = signal<Feedback | null>(null);
  protected readonly checking = signal(false);
  protected readonly practiceAttempt = signal(0);

  // Assessment
  protected readonly assessment = signal<AssessmentView | null>(null);
  protected readonly assessmentStarted = signal(false);
  protected readonly assessmentAnswers = signal<Record<string, AnswerPayload | null>>({});
  protected readonly assessmentResult = signal<AssessmentResult | null>(null);
  protected readonly submittingAssessment = signal(false);

  // Manual / exercises-attempted completion
  protected readonly completing = signal(false);
  protected readonly completionMessage = signal<string | null>(null);

  protected readonly media = computed<Resource[]>(() =>
    (this.lesson.data()?.resources ?? []).filter((r) => r.type === 'VIDEO' || r.type === 'AUDIO'),
  );
  protected readonly links = computed<Resource[]>(() =>
    (this.lesson.data()?.resources ?? []).filter((r) => r.type !== 'VIDEO' && r.type !== 'AUDIO'),
  );
  protected readonly hasAssessment = computed(
    () => !!this.lesson.data()?.activities?.assessment?.questionCount,
  );
  protected readonly currentExercise = computed(
    () => this.practice()?.[this.practiceIndex()] ?? null,
  );
  protected readonly allAssessmentAnswered = computed(() => {
    const a = this.assessment();
    if (!a) return false;
    const answers = this.assessmentAnswers();
    return a.exercises.every((e) => !!answers[e.id]);
  });
  protected readonly answeredCount = computed(
    () => Object.values(this.assessmentAnswers()).filter(Boolean).length,
  );

  protected readonly steps = computed<StepItem[]>(() => {
    const l = this.lesson.data();
    const act = l?.activities;
    const items: StepItem[] = [
      { id: 'learn', label: this.i18n.t('lesson.step.learn'), done: this.step() !== 'learn' },
      {
        id: 'practice',
        label: this.i18n.t('lesson.step.practice'),
        done:
          !!act &&
          act.practiceExerciseCount > 0 &&
          act.practiceExercisesAttempted >= act.practiceExerciseCount,
      },
      {
        id: 'check',
        label: this.hasAssessment()
          ? this.i18n.t('lesson.step.check')
          : this.i18n.t('lesson.step.finish'),
        done: l?.state === 'COMPLETED',
      },
    ];
    // A level exam has no practice set: instructions, then the exam itself.
    return this.isExam() ? items.filter((i) => i.id !== 'practice') : items;
  });
  protected readonly isExam = computed(() => this.lesson.data()?.kind === 'EXAM');
  protected readonly stepIndex = computed(() =>
    this.steps().findIndex((s) => s.id === this.step()),
  );

  constructor() {
    effect(() => {
      this.id();
      this.resetActivities();
      this.step.set('learn');
      this.lesson.reload();
    });
    // Mark the lesson as started once we know it is unlocked and not started yet.
    effect(() => {
      const l = this.lesson.data();
      if (l && !l.locked && l.state === 'AVAILABLE' && l.id === this.id()) {
        this.curriculum.start(l.id).subscribe({ error: () => undefined });
      }
    });
  }

  protected goTo(id: string): void {
    const step = (id === 'practice' && this.isExam() ? 'check' : id) as StepId;
    this.step.set(step);
    if (step === 'practice' && this.practice() === null) this.loadPractice();
    if (step === 'check' && this.hasAssessment() && this.assessment() === null)
      this.loadAssessment();
    scrollToTop();
  }

  // ------------------------------------------------------------------ practice -------
  protected loadPractice(): void {
    this.practiceError.set(false);
    this.exercisesApi.practice(this.id()).subscribe({
      next: (list) => {
        this.practice.set(list);
        const firstUnanswered = list.findIndex((e) => !e.lastAnswer);
        this.practiceIndex.set(firstUnanswered === -1 ? 0 : firstUnanswered);
      },
      error: () => this.practiceError.set(true),
    });
  }

  protected checkPractice(): void {
    const ex = this.currentExercise();
    const answer = this.practiceAnswer();
    if (!ex || !answer || this.checking()) return;
    this.checking.set(true);
    this.exercisesApi.submit(ex.id, answer).subscribe({
      next: (fb) => {
        this.practiceFeedback.set(fb);
        this.checking.set(false);
        this.practice.update(
          (list) =>
            list?.map((e) =>
              e.id === ex.id
                ? { ...e, lastAnswer: { result: fb.result, answeredAt: new Date().toISOString() } }
                : e,
            ) ?? null,
        );
        this.refreshActivities();
      },
      error: (e: unknown) => {
        this.checking.set(false);
        this.toast.error(this.errorText(e));
      },
    });
  }

  protected nextPractice(): void {
    const list = this.practice() ?? [];
    this.practiceFeedback.set(null);
    this.practiceAnswer.set(null);
    if (this.practiceIndex() < list.length - 1) this.practiceIndex.update((i) => i + 1);
    else this.goTo('check');
  }

  protected retryPractice(): void {
    this.practiceFeedback.set(null);
    this.practiceAnswer.set(null);
    this.practiceAttempt.update((n) => n + 1);
  }

  // ---------------------------------------------------------------- assessment -------
  protected loadAssessment(): void {
    const id = this.lesson.data()?.activities?.assessment?.id;
    if (!id) return;
    this.exercisesApi.assessment(id).subscribe({
      next: (a) => this.assessment.set(a),
      error: (e: unknown) => this.toast.error(this.errorText(e)),
    });
  }

  protected startAssessment(): void {
    this.assessmentResult.set(null);
    this.assessmentAnswers.set({});
    this.assessmentStarted.set(true);
    if (this.assessment() === null) this.loadAssessment();
  }

  protected setAssessmentAnswer(exerciseId: string, answer: AnswerPayload | null): void {
    this.assessmentAnswers.update((m) => ({ ...m, [exerciseId]: answer }));
  }

  protected submitAssessment(): void {
    const a = this.assessment();
    if (!a || !this.allAssessmentAnswered() || this.submittingAssessment()) return;
    this.submittingAssessment.set(true);
    const answers = a.exercises.map((e) => ({
      exerciseId: e.id,
      answer: this.assessmentAnswers()[e.id]!,
    }));
    this.exercisesApi.submitAssessment(a.id, answers).subscribe({
      next: (res) => {
        this.submittingAssessment.set(false);
        this.assessmentResult.set(res);
        this.assessmentStarted.set(false);
        if (res.lessonCompleted) this.toast.success(this.i18n.t('lesson.completedToast'));
        this.lesson.reload();
        this.loadAssessment();
        scrollToTop();
      },
      error: (e: unknown) => {
        this.submittingAssessment.set(false);
        this.toast.error(this.errorText(e));
      },
    });
  }

  /** The passage is shown once, above the first of its questions. */
  protected newPassage(i: number): Passage | null {
    const list = this.assessment()?.exercises ?? [];
    const p = list[i]?.passage ?? null;
    return p && p.id !== list[i - 1]?.passage?.id ? p : null;
  }

  /** Share of points earned per skill in the last submission (answers awaiting review left out). */
  protected readonly skillScores = computed(() => {
    const list = this.assessment()?.exercises ?? [];
    const sums = new Map<string, { earned: number; max: number }>();
    for (const f of this.assessmentResult()?.feedback ?? []) {
      const ex = list.find((e) => e.id === f.exerciseId);
      if (!ex || f.result === 'PENDING_REVIEW') continue;
      const s = sums.get(ex.skill) ?? { earned: 0, max: 0 };
      s.earned += f.score * ex.points;
      s.max += ex.points;
      sums.set(ex.skill, s);
    }
    return [...sums].map(([skill, s]) => ({ skill, percent: Math.round((s.earned / s.max) * 100) }));
  });

  protected exerciseTitle(exerciseId: string): string {
    return this.assessment()?.exercises.find((e) => e.id === exerciseId)?.prompt ?? '';
  }

  // ---------------------------------------------------------------- completion -------
  protected complete(): void {
    if (this.completing()) return;
    this.completing.set(true);
    this.completionMessage.set(null);
    this.curriculum.complete(this.id()).subscribe({
      next: () => {
        this.completing.set(false);
        this.toast.success(this.i18n.t('lesson.completedToast'));
        this.lesson.reload();
      },
      error: (e: unknown) => {
        this.completing.set(false);
        const err = toApiError(e);
        this.completionMessage.set(
          err.code === 'COMPLETION_REQUIREMENTS_NOT_MET'
            ? this.i18n.t('lesson.requirementsNotMet')
            : this.errorText(e),
        );
      },
    });
  }

  /** Opens a tutor conversation about this lesson (the server adds the lesson context). */
  protected askTutor(): void {
    if (this.openingTutor()) return;
    this.openingTutor.set(true);
    this.tutorApi.create(this.id()).subscribe({
      next: (conv) => void this.router.navigate(['/app/tutor'], { queryParams: { c: conv.id } }),
      error: (e: unknown) => {
        this.openingTutor.set(false);
        this.toast.error(this.errorText(e));
      },
    });
  }

  protected goToNext(): void {
    const next = this.lesson.data()?.next;
    void this.router.navigate(
      next && next.state !== 'LOCKED' ? ['/app/lessons', next.id] : ['/app/path'],
    );
  }

  private refreshActivities(): void {
    this.curriculum
      .lesson(this.id())
      .subscribe({ next: (l) => this.lesson.set(l), error: () => undefined });
  }

  private resetActivities(): void {
    this.practice.set(null);
    this.practiceIndex.set(0);
    this.practiceAnswer.set(null);
    this.practiceFeedback.set(null);
    this.assessment.set(null);
    this.assessmentStarted.set(false);
    this.assessmentAnswers.set({});
    this.assessmentResult.set(null);
    this.completionMessage.set(null);
  }

  private errorText(e: unknown): string {
    const err = toApiError(e);
    if (err.status === 0) return this.i18n.t('error.offlineBody');
    if (err.code === 'LESSON_LOCKED') return this.i18n.t('lesson.lockedToast');
    if (err.code === 'NO_ATTEMPTS_LEFT') return this.i18n.t('lesson.noAttempts');
    if (err.code === 'INVALID_ANSWER') return this.i18n.t('lesson.invalidAnswer');
    return this.i18n.t('error.genericBody');
  }
}
