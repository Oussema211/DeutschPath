import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import {
  AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { toApiError } from '../../core/api/api-error';
import { PlanService } from '../../core/api/billing-api';
import { AuthService } from '../../core/auth/auth.service';
import { I18nService } from '../../core/i18n/i18n.service';
import { Button } from '../../design-system/button/button';
import { Field, FieldInput } from '../../design-system/field/field';
import { Icon } from '../../design-system/icon/icon';
import { authErrorMessage } from './auth-errors';
import { AuthLayout } from './auth-layout';
import { GoogleButton } from './google-button';

/** Mirrors the backend rule: 8–72 chars with at least one letter and one digit. */
export function passwordPolicy(control: AbstractControl<string>): ValidationErrors | null {
  const v = control.value ?? '';
  if (!v) return null;
  if (v.length < 8 || v.length > 72) return { passwordLength: true };
  if (!/\p{L}/u.test(v) || !/\d/.test(v)) return { passwordMix: true };
  return null;
}

type FieldName = 'displayName' | 'email' | 'password';

@Component({
  selector: 'dp-register',
  imports: [ReactiveFormsModule, RouterLink, AuthLayout, Field, FieldInput, Button, Icon, GoogleButton],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <dp-auth-layout
      [title]="i18n.t('auth.register.title')"
      [subtitle]="i18n.t('auth.register.subtitle', plan.params())"
    >
      <form class="grid gap-5" [formGroup]="form" (ngSubmit)="submit()" novalidate>
        @if (serverError()) {
          <div class="auth-alert" role="alert">
            <dp-icon name="triangle-alert" [size]="18" />
            <span>{{ serverError() }}</span>
          </div>
        }
        <dp-field [label]="i18n.t('auth.displayName')" [error]="fieldError('displayName')">
          <input
            dpInput
            type="text"
            formControlName="displayName"
            autocomplete="given-name"
            maxlength="80"
            placeholder="Amira"
          />
        </dp-field>
        <dp-field [label]="i18n.t('auth.email')" [error]="fieldError('email')">
          <input
            dpInput
            type="email"
            formControlName="email"
            autocomplete="email"
            inputmode="email"
            placeholder="nom@exemple.tn"
          />
        </dp-field>
        <dp-field
          [label]="i18n.t('auth.password')"
          [hint]="i18n.t('auth.passwordHint')"
          [error]="fieldError('password')"
        >
          <div class="relative">
            <input
              dpInput
              [type]="showPassword() ? 'text' : 'password'"
              formControlName="password"
              autocomplete="new-password"
              class="!pe-12"
              placeholder="••••••••••••"
            />
            <button
              type="button"
              class="auth-eye"
              (click)="showPassword.set(!showPassword())"
              [attr.aria-label]="i18n.t(showPassword() ? 'auth.hidePassword' : 'auth.showPassword')"
              [attr.aria-pressed]="showPassword()"
            >
              <dp-icon [name]="showPassword() ? 'eye-off' : 'eye'" [size]="18" />
            </button>
          </div>
        </dp-field>
        @if (strength() > 0) {
          <div class="auth-strength" [attr.data-level]="strength()" aria-hidden="true">
            <span></span><span></span><span></span>
          </div>
        }
        <div class="auth-trial" role="note">
          <dp-icon name="clock" [size]="18" />
          <div>
            <strong>{{ i18n.t('auth.register.trialTitle', plan.params()) }}</strong>
            <span>{{ i18n.t('auth.register.trialBody', plan.params()) }}</span>
          </div>
        </div>
        <button dpButton type="submit" size="lg" [block]="true" [loading]="submitting()" trailingIcon="arrow-right">
          {{ i18n.t('auth.register.submit') }}
        </button>
        <p class="dp-muted m-0 text-center text-sm">
          {{ i18n.t('legal.accept') }}
          <a routerLink="/terms" target="_blank" class="auth-link">{{ i18n.t('legal.terms') }}</a> ·
          <a routerLink="/privacy" target="_blank" class="auth-link">{{ i18n.t('legal.privacy') }}</a>
        </p>
        <dp-google-button (credential)="google($event)" />
        <p class="dp-muted m-0 text-center text-sm">
          {{ i18n.t('auth.register.haveAccount') }}
          <a routerLink="/login" class="auth-link">{{ i18n.t('auth.login') }}</a>
        </p>
      </form>
    </dp-auth-layout>
  `,
  styleUrl: './auth.css',
})
export class Register {
  protected readonly i18n = inject(I18nService);
  protected readonly plan = inject(PlanService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder);

  protected readonly showPassword = signal(false);
  protected readonly submitting = signal(false);
  protected readonly serverError = signal<string | null>(null);
  private readonly submitted = signal(false);
  private readonly serverFieldErrors = signal<Partial<Record<FieldName, string>>>({});

  protected readonly form = this.fb.nonNullable.group({
    displayName: ['', [Validators.required, Validators.maxLength(80)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(254)]],
    password: ['', [Validators.required, passwordPolicy]],
  });
  private readonly events = toSignal(this.form.events);

  protected readonly strength = computed(() => {
    this.events();
    const v = this.form.controls.password.value;
    if (!v) return 0;
    let s = 0;
    if (v.length >= 8) s++;
    if (/\p{L}/u.test(v) && /\d/.test(v)) s++;
    if (v.length >= 12 && /[^\p{L}\d]/u.test(v)) s++;
    return Math.max(1, s);
  });

  protected fieldError(name: FieldName): string | null {
    this.events();
    const server = this.serverFieldErrors()[name];
    const c = this.form.controls[name];
    if (server && c.pristine) return server;
    if (c.valid || !(c.touched || this.submitted())) return null;
    if (c.hasError('required')) return this.i18n.t('validation.required');
    if (c.hasError('email')) return this.i18n.t('validation.email');
    if (c.hasError('passwordLength')) return this.i18n.t('validation.passwordLength');
    if (c.hasError('passwordMix')) return this.i18n.t('validation.passwordMix');
    if (c.hasError('maxlength')) return this.i18n.t('validation.tooLong');
    return null;
  }

  protected google(credential: string): void {
    this.serverError.set(null);
    this.submitting.set(true);
    this.auth.loginWithGoogle(credential).subscribe({
      // New Google accounts go through onboarding; returning ones land in the app (guards decide).
      next: (u) => void this.router.navigateByUrl(u.onboardingCompleted ? '/app' : '/welcome'),
      error: (e: unknown) => {
        this.submitting.set(false);
        this.serverError.set(authErrorMessage(e, this.i18n));
      },
    });
  }

  protected submit(): void {
    this.submitted.set(true);
    this.form.markAllAsTouched();
    this.serverError.set(null);
    this.serverFieldErrors.set({});
    if (this.form.invalid || this.submitting()) return;
    this.submitting.set(true);
    const v = this.form.getRawValue();
    this.auth
      .register({ displayName: v.displayName.trim(), email: v.email.trim(), password: v.password })
      .subscribe({
        next: () => void this.router.navigateByUrl('/welcome'),
        error: (e: unknown) => {
          const err = toApiError(e);
          this.submitting.set(false);
          Object.values(this.form.controls).forEach((c) => c.markAsPristine());
          if (err.code === 'EMAIL_TAKEN') {
            this.serverFieldErrors.set({ email: this.i18n.t('auth.error.emailTaken') });
          } else if (err.code === 'VALIDATION_FAILED') {
            const mapped: Partial<Record<FieldName, string>> = {};
            for (const key of Object.keys(err.fieldErrors) as FieldName[])
              mapped[key] = this.i18n.t('validation.invalid');
            this.serverFieldErrors.set(mapped);
          } else {
            this.serverError.set(
              err.status === 0
                ? this.i18n.t('error.offlineBody')
                : this.i18n.t('error.genericBody'),
            );
          }
        },
      });
  }
}
