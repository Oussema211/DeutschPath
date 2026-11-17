import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ProfileApi } from '../../core/api/apis';
import { toApiError } from '../../core/api/api-error';
import type { Profile } from '../../core/api/models';
import { AuthService } from '../../core/auth/auth.service';
import { I18nService, LOCALES, type Locale } from '../../core/i18n/i18n.service';
import { ThemeService, type ThemePreference } from '../../core/theme/theme.service';
import { Avatar } from '../../design-system/avatar/avatar';
import { Button } from '../../design-system/button/button';
import { Field, FieldInput } from '../../design-system/field/field';
import { Segmented, type SegmentOption } from '../../design-system/segmented/segmented';
import { ToastService } from '../../design-system/toast/toast';
import { createLoader } from '../../shared/loader';
import { PageState } from '../../shared/page-state';

@Component({
  selector: 'dp-profile',
  imports: [ReactiveFormsModule, Avatar, Button, Field, FieldInput, Segmented, PageState],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './profile.html',
  styleUrl: './student.css',
  styles: `
    .pf-head {
      display: flex;
      align-items: center;
      gap: 16px;
    }
    .pf-form {
      display: grid;
      gap: 18px;
      padding: 24px;
    }
    .pf-row {
      display: grid;
      gap: 18px;
    }
    @media (min-width: 48rem) {
      .pf-row {
        grid-template-columns: 1fr 1fr;
      }
    }
    .pf-actions {
      display: flex;
      flex-wrap: wrap;
      justify-content: space-between;
      gap: 12px;
    }
  `,
})
export class ProfilePage {
  protected readonly i18n = inject(I18nService);
  protected readonly theme = inject(ThemeService);
  private readonly api = inject(ProfileApi);
  private readonly auth = inject(AuthService);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(FormBuilder);

  protected readonly state = createLoader<Profile>(() => this.api.get());
  protected readonly saving = signal(false);
  protected readonly locales = LOCALES;
  protected readonly goals = [
    'AUSBILDUNG',
    'STUDIUM',
    'PFLEGE',
    'FAMILY',
    'EXAM',
    'WORK',
    'PERSONAL',
  ];
  protected readonly minDate = new Date(Date.now() + 86400000).toISOString().slice(0, 10);

  protected readonly form = this.fb.group({
    displayName: this.fb.nonNullable.control('', [Validators.required, Validators.maxLength(80)]),
    uiLocale: this.fb.nonNullable.control<'fr' | 'ar' | 'en'>('fr'),
    derjaScript: this.fb.nonNullable.control<'ARABIC' | 'LATIN'>('ARABIC'),
    learningGoal: this.fb.control<string | null>(null),
    dailyMinutes: this.fb.control<number | null>(null, [Validators.min(5), Validators.max(240)]),
    targetLevel: this.fb.control<string | null>(null),
    targetDate: this.fb.control<string | null>(null),
  });
  private readonly events = toSignal(this.form.events);

  protected readonly themeOptions = computed<SegmentOption<ThemePreference>[]>(() => [
    { value: 'system', label: this.i18n.t('theme.system'), icon: 'monitor' },
    { value: 'light', label: this.i18n.t('theme.light'), icon: 'sun' },
    { value: 'dark', label: this.i18n.t('theme.dark'), icon: 'moon' },
  ]);

  constructor() {
    effect(() => {
      const p = this.state.data();
      if (p) {
        this.form.reset({
          displayName: p.displayName,
          uiLocale: p.uiLocale,
          derjaScript: p.derjaScript,
          learningGoal: p.learningGoal,
          dailyMinutes: p.dailyMinutes,
          targetLevel: p.targetLevel,
          targetDate: p.targetDate,
        });
      }
    });
  }

  protected error(name: 'displayName' | 'dailyMinutes' | 'targetDate'): string | null {
    this.events();
    const c = this.form.controls[name];
    if (c.valid || !c.touched) return null;
    if (c.hasError('required')) return this.i18n.t('validation.required');
    if (c.hasError('min') || c.hasError('max')) return this.i18n.t('validation.minutesRange');
    if (c.hasError('server')) return this.i18n.t('validation.invalid');
    return this.i18n.t('validation.invalid');
  }

  protected save(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.saving()) return;
    this.saving.set(true);
    const v = this.form.getRawValue();
    this.api
      .update({
        displayName: v.displayName.trim(),
        uiLocale: v.uiLocale,
        derjaScript: v.derjaScript,
        learningGoal: v.learningGoal || null,
        dailyMinutes: v.dailyMinutes ? Number(v.dailyMinutes) : null,
        targetLevel: v.targetLevel || null,
        targetDate: v.targetDate || null,
      })
      .subscribe({
        next: (p) => {
          this.saving.set(false);
          this.state.set(p);
          this.i18n.setLocale(p.uiLocale as Locale);
          this.auth.patchUser({ displayName: p.displayName });
          this.toast.success(this.i18n.t('profile.saved'));
        },
        error: (e: unknown) => {
          this.saving.set(false);
          const err = toApiError(e);
          if (err.code === 'VALIDATION_FAILED') {
            for (const key of Object.keys(err.fieldErrors)) {
              const c = this.form.get(key);
              c?.setErrors({ server: true });
              c?.markAsTouched();
            }
          }
          this.toast.error(
            err.status === 0 ? this.i18n.t('error.offlineBody') : this.i18n.t('profile.saveError'),
          );
        },
      });
  }

  protected logout(): void {
    this.auth.logout().subscribe();
  }
}
