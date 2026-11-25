import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { ProfileApi } from '../../core/api/apis';
import { toApiError } from '../../core/api/api-error';
import { PlanService } from '../../core/api/billing-api';
import { AuthService } from '../../core/auth/auth.service';
import { I18nService } from '../../core/i18n/i18n.service';
import type { MessageKey } from '../../core/i18n/messages.fr';
import { Logo } from '../../design-system/brand/logo';
import { Button } from '../../design-system/button/button';
import { Icon } from '../../design-system/icon/icon';
import type { IconName } from '../../design-system/icon/icon.registry';
import { Stepper, type StepItem } from '../../design-system/stepper/stepper';
import { ToastService } from '../../design-system/toast/toast';

interface Choice<T> {
  value: T;
  icon?: IconName;
  label: MessageKey;
  hint?: MessageKey;
}

@Component({
  selector: 'dp-onboarding',
  imports: [Logo, Button, Icon, Stepper],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './onboarding.html',
  styleUrl: './onboarding.css',
})
export class Onboarding {
  protected readonly i18n = inject(I18nService);
  protected readonly plan = inject(PlanService);
  private readonly api = inject(ProfileApi);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);

  protected readonly step = signal(0);
  /** Decorative photo per step (large screens only). */
  protected readonly visuals = ['study-group', 'berlin-day', 'brandenburger-tor'] as const;
  protected readonly captions = ['Los geht’s!', 'Schritt für Schritt.', 'Willkommen in Deutschland.'];
  protected readonly goal = signal<string | null>(null);
  protected readonly minutes = signal<number | null>(null);
  protected readonly startLevel = signal<'A0' | 'A1' | null>(null);
  protected readonly targetLevel = signal<string | null>(null);
  protected readonly saving = signal(false);

  protected readonly name = computed(() => this.auth.user()?.displayName ?? '');

  protected readonly steps = computed<StepItem[]>(() => [
    { id: 'goal', label: this.i18n.t('onb.step.goal'), done: this.step() > 0 },
    { id: 'time', label: this.i18n.t('onb.step.time'), done: this.step() > 1 },
    { id: 'level', label: this.i18n.t('onb.step.level'), done: false },
  ]);

  protected readonly goals: Choice<string>[] = [
    {
      value: 'AUSBILDUNG',
      icon: 'graduation-cap',
      label: 'goal.AUSBILDUNG',
      hint: 'goal.AUSBILDUNG.hint',
    },
    { value: 'STUDIUM', icon: 'book-open', label: 'goal.STUDIUM', hint: 'goal.STUDIUM.hint' },
    { value: 'PFLEGE', icon: 'users', label: 'goal.PFLEGE', hint: 'goal.PFLEGE.hint' },
    { value: 'FAMILY', icon: 'home', label: 'goal.FAMILY', hint: 'goal.FAMILY.hint' },
    { value: 'EXAM', icon: 'target', label: 'goal.EXAM', hint: 'goal.EXAM.hint' },
    { value: 'WORK', icon: 'flag', label: 'goal.WORK', hint: 'goal.WORK.hint' },
    { value: 'PERSONAL', icon: 'star', label: 'goal.PERSONAL', hint: 'goal.PERSONAL.hint' },
  ];

  protected readonly minuteChoices: Choice<number>[] = [
    { value: 10, label: 'onb.time.10', hint: 'onb.time.10.hint' },
    { value: 20, label: 'onb.time.20', hint: 'onb.time.20.hint' },
    { value: 30, label: 'onb.time.30', hint: 'onb.time.30.hint' },
    { value: 45, label: 'onb.time.45', hint: 'onb.time.45.hint' },
  ];

  protected readonly levels: Choice<'A0' | 'A1'>[] = [
    { value: 'A0', icon: 'sparkles', label: 'onb.level.A0', hint: 'onb.level.A0.hint' },
    { value: 'A1', icon: 'book-open', label: 'onb.level.A1', hint: 'onb.level.A1.hint' },
  ];

  protected readonly targets = ['A1', 'A2', 'B1', 'B2'];

  protected readonly canContinue = computed(
    () => [this.goal() !== null, this.minutes() !== null, this.startLevel() !== null][this.step()],
  );

  protected next(): void {
    if (!this.canContinue()) return;
    if (this.step() < 2) this.step.update((s) => s + 1);
    else this.finish();
  }

  protected back(): void {
    this.step.update((s) => Math.max(0, s - 1));
  }

  private finish(): void {
    if (this.saving()) return;
    this.saving.set(true);
    this.api
      .onboarding({
        learningGoal: this.goal()!,
        dailyMinutes: this.minutes()!,
        startLevel: this.startLevel()!,
        targetLevel: this.targetLevel(),
      })
      .subscribe({
        next: () => {
          this.auth.patchUser({ onboardingCompleted: true });
          void this.router.navigateByUrl('/app');
        },
        error: (e: unknown) => {
          this.saving.set(false);
          this.toast.error(
            toApiError(e).status === 0
              ? this.i18n.t('error.offlineBody')
              : this.i18n.t('error.genericBody'),
          );
        },
      });
  }
}
