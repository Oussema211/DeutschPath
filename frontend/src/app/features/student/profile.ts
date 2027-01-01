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
import { RouterLink } from '@angular/router';
import { ProfileApi } from '../../core/api/apis';
import { toApiError } from '../../core/api/api-error';
import type { Profile } from '../../core/api/models';
import { AuthService } from '../../core/auth/auth.service';
import { I18nService, LOCALES, type Locale } from '../../core/i18n/i18n.service';
import { InstallService } from '../../core/pwa/install.service';
import { ThemeService, type ThemePreference } from '../../core/theme/theme.service';
import { passwordPolicy } from '../auth/register';
import { authErrorMessage } from '../auth/auth-errors';
import { Avatar } from '../../design-system/avatar/avatar';
import { Icon } from '../../design-system/icon/icon';
import { Button } from '../../design-system/button/button';
import { Field, FieldInput } from '../../design-system/field/field';
import { Segmented, type SegmentOption } from '../../design-system/segmented/segmented';
import { ToastService } from '../../design-system/toast/toast';
import { createLoader } from '../../shared/loader';
import { PageState } from '../../shared/page-state';

@Component({
  selector: 'dp-profile',
  imports: [ReactiveFormsModule, Avatar, Button, Field, FieldInput, Segmented, PageState, Icon, RouterLink],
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
    .pf-badges {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
    }
    .pf-badge {
      display: inline-flex;
      align-items: center;
      gap: 6px;
      padding: 4px 10px;
      border-radius: 999px;
      font-size: var(--text-small);
      font-weight: 600;
      background: var(--surface-2);
      color: var(--muted);
    }
    .pf-badge--ok {
      background: var(--olive-soft);
      color: var(--olive);
    }
    .pf-badge--warn {
      background: var(--accent-soft);
      color: var(--state-progress);
    }
    .pf-legal { color: var(--primary); }
    .pf-danger {
      border: 1px solid var(--danger);
      border-radius: var(--radius-md);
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
  protected readonly auth = inject(AuthService);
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

  // ---- Security: change password, or set the first one on a Google account
  protected readonly savingPassword = signal(false);
  protected readonly passwordError = signal<string | null>(null);
  protected readonly passwordForm = this.fb.nonNullable.group({
    currentPassword: [''],
    newPassword: ['', [Validators.required, passwordPolicy]],
  });
  private readonly passwordEvents = toSignal(this.passwordForm.events);
  protected readonly hasPassword = computed(() => this.auth.user()?.hasPassword ?? true);

  protected newPasswordError(): string | null {
    this.passwordEvents();
    const c = this.passwordForm.controls.newPassword;
    if (c.valid || !c.touched) return null;
    if (c.hasError('required')) return this.i18n.t('validation.required');
    if (c.hasError('passwordLength')) return this.i18n.t('validation.passwordLength');
    if (c.hasError('passwordMix')) return this.i18n.t('validation.passwordMix');
    return this.i18n.t('validation.invalid');
  }

  protected savePassword(): void {
    this.passwordForm.markAllAsTouched();
    this.passwordError.set(null);
    const v = this.passwordForm.getRawValue();
    if (this.hasPassword() && !v.currentPassword) {
      this.passwordForm.controls.currentPassword.setErrors({ required: true });
      this.passwordError.set(this.i18n.t('auth.error.wrongPassword'));
      return;
    }
    if (this.passwordForm.invalid || this.savingPassword()) return;
    this.savingPassword.set(true);
    this.auth.changePassword(v.newPassword, v.currentPassword || undefined).subscribe({
      next: () => {
        this.savingPassword.set(false);
        this.passwordForm.reset();
        this.toast.success(this.i18n.t('profile.security.saved'));
      },
      error: (e: unknown) => {
        this.savingPassword.set(false);
        this.passwordError.set(authErrorMessage(e, this.i18n));
      },
    });
  }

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
          const languageChanged = p.uiLocale !== this.i18n.locale();
          this.i18n.setLocale(p.uiLocale as Locale);
          this.auth.patchUser({ displayName: p.displayName, uiLocale: p.uiLocale });
          this.toast.success(this.i18n.t('profile.saved'));
          // Lessons and exercises already loaded must come back in the new language.
          if (languageChanged) setTimeout(() => location.reload(), 600);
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

  // ---- Personal data: download, delete the account
  protected readonly install = inject(InstallService);
  protected readonly isStaff = computed(() => this.auth.hasRole('ADMIN', 'TEACHER'));
  protected readonly exporting = signal(false);
  protected readonly deleting = signal(false);
  protected readonly deletePending = signal(false);
  protected readonly deleteError = signal<string | null>(null);

  protected exportData(): void {
    if (this.exporting()) return;
    this.exporting.set(true);
    this.api.exportData().subscribe({
      next: (blob) => {
        this.exporting.set(false);
        const url = URL.createObjectURL(blob);
        const a = Object.assign(document.createElement('a'), { href: url, download: 'deutschpath-data.json' });
        a.click();
        setTimeout(() => URL.revokeObjectURL(url), 10_000);
      },
      error: () => {
        this.exporting.set(false);
        this.toast.error(this.i18n.t('privacy.exportError'));
      },
    });
  }

  protected deleteAccount(value: string): void {
    if (this.deletePending()) return;
    if (!value.trim()) {
      this.deleteError.set(this.i18n.t('validation.required'));
      return;
    }
    this.deletePending.set(true);
    this.deleteError.set(null);
    this.api.deleteAccount(this.hasPassword() ? { password: value } : { email: value }).subscribe({
      next: () => {
        this.auth.accountDeleted();
        this.toast.success(this.i18n.t('privacy.deleted'));
      },
      error: (e: unknown) => {
        this.deletePending.set(false);
        this.deleteError.set(authErrorMessage(e, this.i18n));
      },
    });
  }

  protected logout(): void {
    this.auth.logout().subscribe();
  }
}
