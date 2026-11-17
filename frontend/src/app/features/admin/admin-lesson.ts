import { ChangeDetectionStrategy, Component, effect, inject, input, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import {
  AdminApi,
  type AdminLessonEditor,
  type AdminLessonExercises,
  type AdminOption,
} from '../../core/api/apis';
import { toApiError } from '../../core/api/api-error';
import { I18nService } from '../../core/i18n/i18n.service';
import { Badge } from '../../design-system/badge/badge';
import { Button } from '../../design-system/button/button';
import { Field, FieldInput } from '../../design-system/field/field';
import { ToastService } from '../../design-system/toast/toast';
import { createLoader } from '../../shared/loader';
import { PageState } from '../../shared/page-state';

const SKILLS = ['GRAMMAR', 'VOCABULARY', 'LISTENING', 'READING', 'WRITING', 'SPEAKING'];

@Component({
  selector: 'dp-admin-lesson',
  imports: [ReactiveFormsModule, RouterLink, Badge, Button, Field, FieldInput, PageState],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['../student/student.css', './admin.css'],
  templateUrl: './admin-lesson.html',
})
export class AdminLesson {
  readonly id = input.required<string>();

  protected readonly i18n = inject(I18nService);
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(FormBuilder);

  protected readonly lesson = createLoader<AdminLessonEditor>(() => this.api.lesson(this.id()), {
    immediate: false,
  });
  protected readonly exercises = signal<AdminLessonExercises | null>(null);
  protected readonly saving = signal(false);
  protected readonly skills = SKILLS;

  protected readonly meta = this.fb.nonNullable.group({
    title: ['', [Validators.required, Validators.maxLength(160)]],
    summary: ['', Validators.maxLength(500)],
    explanation: [''],
    estimatedMinutes: [15, [Validators.required, Validators.min(1), Validators.max(240)]],
    status: ['DRAFT'],
    completionRule: ['ASSESSMENT_PASSED'],
  });

  // New objective / resource / exercise drafts
  protected readonly newObjective = signal('');
  protected readonly newObjectiveSkill = signal('GRAMMAR');
  protected readonly newResource = this.fb.nonNullable.group({
    type: ['VIDEO'],
    title: ['', Validators.required],
    url: ['', [Validators.required, Validators.pattern(/^https:\/\/.+/)]],
  });
  protected readonly assessmentForm = this.fb.group({
    title: this.fb.nonNullable.control('', [Validators.required, Validators.maxLength(160)]),
    passingScore: this.fb.nonNullable.control(80, [
      Validators.required,
      Validators.min(1),
      Validators.max(100),
    ]),
    maxAttempts: this.fb.control<number | null>(null, [Validators.min(1), Validators.max(50)]),
  });
  protected readonly exType = signal<'MULTIPLE_CHOICE' | 'TRUE_FALSE' | 'FILL_BLANK'>(
    'MULTIPLE_CHOICE',
  );
  protected readonly exTarget = signal<'PRACTICE' | 'ASSESSMENT'>('PRACTICE');
  protected readonly exForm = this.fb.nonNullable.group({
    prompt: ['', Validators.required],
    skill: ['GRAMMAR'],
    objectiveId: [''],
    errorTag: ['', Validators.pattern(/^[a-z0-9_]*$/)],
    explanation: [''],
    options: [''], // one per line; prefix the correct one(s) with *
    answers: [''], // FILL_BLANK: one line per blank, accepted variants separated by |
  });

  constructor() {
    effect(() => {
      this.id();
      this.lesson.reload();
      this.loadExercises();
    });
    effect(() => {
      const l = this.lesson.data();
      if (!l) return;
      this.meta.reset({
        title: l.title,
        summary: l.summary ?? '',
        explanation: l.explanation ?? '',
        estimatedMinutes: l.estimatedMinutes,
        status: l.status,
        completionRule: l.completionRule,
      });
    });
  }

  protected saveMeta(): void {
    const l = this.lesson.data();
    this.meta.markAllAsTouched();
    if (!l || this.meta.invalid) return;
    const v = this.meta.getRawValue();
    this.run(
      this.api.updateLesson(l.id, {
        ...v,
        estimatedMinutes: Number(v.estimatedMinutes),
        prerequisiteIds: l.prerequisiteIds,
      }),
    );
  }

  protected addObjective(): void {
    const l = this.lesson.data();
    const text = this.newObjective().trim();
    if (!l || !text) return;
    const items = [
      ...l.objectives.map((o) => ({ description: o.description, skill: o.skill })),
      { description: text, skill: this.newObjectiveSkill() },
    ];
    this.run(this.api.replace(l.id, 'objectives', items), () => this.newObjective.set(''));
  }

  protected removeObjective(index: number): void {
    const l = this.lesson.data();
    if (!l) return;
    const items = l.objectives
      .filter((_, i) => i !== index)
      .map((o) => ({ description: o.description, skill: o.skill }));
    this.run(this.api.replace(l.id, 'objectives', items));
  }

  protected addResource(): void {
    const l = this.lesson.data();
    this.newResource.markAllAsTouched();
    if (!l || this.newResource.invalid) return;
    const items = [...l.resources.map(({ id: _id, ...r }) => r), this.newResource.getRawValue()];
    this.run(this.api.replace(l.id, 'resources', items), () =>
      this.newResource.reset({ type: 'VIDEO', title: '', url: '' }),
    );
  }

  protected removeResource(index: number): void {
    const l = this.lesson.data();
    if (!l) return;
    this.run(
      this.api.replace(
        l.id,
        'resources',
        l.resources.filter((_, i) => i !== index).map(({ id: _id, ...r }) => r),
      ),
    );
  }

  protected saveAssessment(): void {
    this.assessmentForm.markAllAsTouched();
    if (this.assessmentForm.invalid) return;
    const v = this.assessmentForm.getRawValue();
    this.api
      .saveAssessment(this.id(), {
        title: v.title,
        passingScore: Number(v.passingScore),
        maxAttempts: v.maxAttempts ? Number(v.maxAttempts) : null,
      })
      .subscribe({
        next: () => {
          this.toast.success(this.i18n.t('admin.saved'));
          this.loadExercises();
        },
        error: (e: unknown) => this.fail(e),
      });
  }

  protected createExercise(): void {
    this.exForm.markAllAsTouched();
    if (this.exForm.invalid) return;
    const v = this.exForm.getRawValue();
    const type = this.exType();
    let options: AdminOption[] = [];
    let config: Record<string, unknown> = {};
    if (type === 'FILL_BLANK') {
      config = {
        blanks: v.answers
          .split('\n')
          .map((l) => l.trim())
          .filter(Boolean)
          .map((l) => ({
            accepted: l
              .split('|')
              .map((x) => x.trim())
              .filter(Boolean),
          })),
        caseSensitive: false,
      };
    } else if (type === 'TRUE_FALSE') {
      const correctIsTrue = v.options.trim().toLowerCase() !== 'faux';
      options = [
        { label: this.i18n.t('admin.ex.true'), correct: correctIsTrue },
        { label: this.i18n.t('admin.ex.false'), correct: !correctIsTrue },
      ];
    } else {
      options = v.options
        .split('\n')
        .map((l) => l.trim())
        .filter(Boolean)
        .map((l) => ({ label: l.replace(/^\*\s*/, ''), correct: l.startsWith('*') }));
    }
    this.api
      .createExercise(this.id(), {
        target: this.exTarget(),
        type,
        prompt: v.prompt,
        skill: v.skill,
        objectiveId: v.objectiveId || null,
        errorTag: v.errorTag || null,
        explanation: v.explanation || null,
        options,
        config,
      })
      .subscribe({
        next: () => {
          this.toast.success(this.i18n.t('admin.saved'));
          this.exForm.reset({
            prompt: '',
            skill: v.skill,
            objectiveId: v.objectiveId,
            errorTag: '',
            explanation: '',
            options: '',
            answers: '',
          });
          this.loadExercises();
        },
        error: (e: unknown) => this.fail(e),
      });
  }

  protected deleteExercise(id: string): void {
    this.api.deleteExercise(id).subscribe({
      next: () => {
        this.toast.success(this.i18n.t('admin.deleted'));
        this.loadExercises();
      },
      error: (e: unknown) => this.fail(e),
    });
  }

  protected answerKey(e: {
    type: string;
    options: AdminOption[];
    config: Record<string, unknown>;
  }): string {
    if (e.options.length) {
      if (e.type === 'SENTENCE_ORDER') return e.options.map((o) => o.label).join(' ');
      if (e.type === 'MATCHING')
        return e.options
          .filter((o) => o.side === 'LEFT')
          .map(
            (l) =>
              `${l.label} → ${e.options.find((r) => r.side === 'RIGHT' && r.matchKey === l.matchKey)?.label ?? '?'}`,
          )
          .join(' ; ');
      return e.options
        .filter((o) => o.correct)
        .map((o) => o.label)
        .join(' / ');
    }
    const blanks = e.config['blanks'] as { accepted: string[] }[] | undefined;
    if (blanks) return blanks.map((b) => b.accepted.join(' | ')).join(' ; ');
    const accepted = e.config['accepted'] as string[] | undefined;
    if (accepted) return accepted.join(' | ');
    return (e.config['sampleAnswer'] as string | undefined) ?? '—';
  }

  private loadExercises(): void {
    this.api.exercises(this.id()).subscribe({
      next: (x) => {
        this.exercises.set(x);
        if (x.assessment)
          this.assessmentForm.reset({
            title: x.assessment.title,
            passingScore: x.assessment.passingScore,
            maxAttempts: x.assessment.maxAttempts,
          });
        else
          this.assessmentForm.reset({
            title: this.lesson.data() ? `Contrôle : ${this.lesson.data()!.title}` : '',
            passingScore: 80,
            maxAttempts: null,
          });
      },
      error: () => this.exercises.set(null),
    });
  }

  private run(call: import('rxjs').Observable<AdminLessonEditor>, after?: () => void): void {
    this.saving.set(true);
    call.subscribe({
      next: (l) => {
        this.saving.set(false);
        this.lesson.set(l);
        after?.();
        this.toast.success(this.i18n.t('admin.saved'));
      },
      error: (e: unknown) => this.fail(e),
    });
  }

  private fail(e: unknown): void {
    this.saving.set(false);
    const err = toApiError(e);
    this.toast.error(
      err.status === 400 || err.status === 409 ? err.message : this.i18n.t('error.genericBody'),
    );
  }
}
