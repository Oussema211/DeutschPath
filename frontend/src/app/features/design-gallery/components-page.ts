import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Avatar } from '../../design-system/avatar/avatar';
import { Badge, GenderTag, LevelBadge } from '../../design-system/badge/badge';
import { Button } from '../../design-system/button/button';
import { EmptyState } from '../../design-system/empty-state/empty-state';
import { Field, FieldInput } from '../../design-system/field/field';
import { IllusCardsDone, IllusOffline } from '../../design-system/illustrations/illustrations';
import { LessonStateIndicator } from '../../design-system/lesson-state/lesson-state';
import { ProgressBar, ProgressRing } from '../../design-system/progress/progress';
import { Segmented } from '../../design-system/segmented/segmented';
import { Skeleton } from '../../design-system/skeleton/skeleton';
import { Stepper, type StepItem } from '../../design-system/stepper/stepper';
import { Switch } from '../../design-system/switch/switch';
import { ToastService } from '../../design-system/toast/toast';

@Component({
  selector: 'dp-components-page',
  imports: [
    ReactiveFormsModule,
    Avatar,
    Badge,
    GenderTag,
    LevelBadge,
    Button,
    EmptyState,
    Field,
    FieldInput,
    IllusCardsDone,
    IllusOffline,
    LessonStateIndicator,
    ProgressBar,
    ProgressRing,
    Segmented,
    Skeleton,
    Stepper,
    Switch,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './gallery.css',
  templateUrl: './components-page.html',
})
export class ComponentsPage {
  private readonly toast = inject(ToastService);
  private readonly fb = inject(FormBuilder);

  protected readonly busy = signal(false);
  protected readonly progress = signal(64);
  protected readonly notify = signal(true);
  protected readonly speed = signal<'slow' | 'normal'>('normal');
  protected readonly activeStep = signal(1);
  protected readonly submitted = signal(false);

  protected readonly steps: StepItem[] = [
    { id: 'video', label: 'Vidéo', done: true },
    { id: 'notes', label: 'Notes' },
    { id: 'practice', label: 'Pratique' },
    { id: 'ai', label: 'Tâche IA' },
    { id: 'mastery', label: 'Maîtrise', locked: true },
  ];

  protected readonly form = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required, Validators.minLength(8)]],
    note: [''],
  });
  /** Emits on value, status and touched changes — keeps error messages reactive. */
  private readonly formEvents = toSignal(this.form.events);

  protected error(name: 'email' | 'password'): string | null {
    this.formEvents(); // re-evaluate on any form event
    const control = this.form.controls[name];
    if (!(control.touched || this.submitted()) || control.valid) return null;
    if (control.hasError('required')) return 'Ce champ est obligatoire.';
    if (control.hasError('email')) return 'Saisis une adresse e-mail valide (ex. lina@mail.tn).';
    if (control.hasError('minlength')) return 'Au moins 8 caractères.';
    return null;
  }

  protected submitDemo(): void {
    this.submitted.set(true);
    this.form.markAllAsTouched();
    if (this.form.invalid) {
      this.toast.error('Le formulaire contient des erreurs.');
      return;
    }
    this.toast.success('Formulaire valide — démonstration uniquement, rien n’est envoyé.');
  }

  protected selectStep(id: string): void {
    const index = this.steps.findIndex((s) => s.id === id);
    if (index >= 0) this.activeStep.set(index);
  }

  protected simulateBusy(): void {
    this.busy.set(true);
    setTimeout(() => this.busy.set(false), 1600);
  }

  protected showToast(tone: 'info' | 'success' | 'error'): void {
    const text = {
      info: 'Ta prochaine révision est prévue demain.',
      success: 'Leçon terminée. Bravo !',
      error: 'Connexion perdue. Réessaie dans un instant.',
    }[tone];
    this.toast.show(text, tone);
  }

  protected setProgress(event: Event): void {
    this.progress.set(Number((event.target as HTMLInputElement).value));
  }
}
