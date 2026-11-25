import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { I18nService } from '../../core/i18n/i18n.service';
import { Button } from '../../design-system/button/button';
import { Field, FieldInput } from '../../design-system/field/field';
import { Icon } from '../../design-system/icon/icon';
import { authErrorMessage } from './auth-errors';
import { AuthLayout } from './auth-layout';
import { GoogleButton } from './google-button';

/** Only same-app relative paths are accepted as post-login redirects (no open redirect). */
export function safeReturnUrl(url: string | null | undefined): string {
  return url && url.startsWith('/') && !url.startsWith('//') && !url.startsWith('/\\')
    ? url
    : '/app';
}

@Component({
  selector: 'dp-login',
  imports: [ReactiveFormsModule, RouterLink, AuthLayout, Field, FieldInput, Button, Icon, GoogleButton],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <dp-auth-layout [title]="i18n.t('auth.login.title')" [subtitle]="i18n.t('auth.login.subtitle')">
      <form class="grid gap-5" [formGroup]="form" (ngSubmit)="submit()" novalidate>
        @if (serverError()) {
          <div class="auth-alert" role="alert">
            <dp-icon name="triangle-alert" [size]="18" />
            <span>{{ serverError() }}</span>
          </div>
        }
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
        <dp-field [label]="i18n.t('auth.password')" [error]="fieldError('password')">
          <div class="relative">
            <input
              dpInput
              [type]="showPassword() ? 'text' : 'password'"
              formControlName="password"
              autocomplete="current-password"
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
        <div class="auth-row text-sm">
          <a routerLink="/forgot-password" class="auth-link">{{ i18n.t('auth.forgot.link') }}</a>
          <a routerLink="/login/code" [queryParams]="{ returnUrl: returnUrl() }" class="auth-link">
            {{ i18n.t('auth.code.link') }}
          </a>
        </div>
        <button dpButton type="submit" size="lg" [block]="true" [loading]="submitting()" trailingIcon="arrow-right">
          {{ i18n.t('auth.login.submit') }}
        </button>
        <dp-google-button (credential)="google($event)" />
        <p class="dp-muted m-0 text-center text-sm">
          {{ i18n.t('auth.login.noAccount') }}
          <a routerLink="/register" class="auth-link">{{ i18n.t('auth.register') }}</a>
        </p>
      </form>
    </dp-auth-layout>
  `,
  styleUrl: './auth.css',
})
export class Login {
  readonly returnUrl = input<string | undefined>(undefined);

  protected readonly i18n = inject(I18nService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder);

  protected readonly showPassword = signal(false);
  protected readonly submitting = signal(false);
  protected readonly serverError = signal<string | null>(null);
  private readonly submitted = signal(false);

  protected readonly form = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required]],
  });
  private readonly events = toSignal(this.form.events);

  protected fieldError(name: 'email' | 'password'): string | null {
    this.events();
    const c = this.form.controls[name];
    if (c.valid || !(c.touched || this.submitted())) return null;
    if (c.hasError('required')) return this.i18n.t('validation.required');
    if (c.hasError('email')) return this.i18n.t('validation.email');
    return null;
  }

  protected submit(): void {
    this.submitted.set(true);
    this.form.markAllAsTouched();
    this.serverError.set(null);
    if (this.form.invalid || this.submitting()) return;
    this.submitting.set(true);
    const { email, password } = this.form.getRawValue();
    this.auth.login(email.trim(), password).subscribe({
      next: () => void this.router.navigateByUrl(safeReturnUrl(this.returnUrl())),
      error: (e: unknown) => {
        this.submitting.set(false);
        this.serverError.set(authErrorMessage(e, this.i18n));
      },
    });
  }

  protected google(credential: string): void {
    this.serverError.set(null);
    this.submitting.set(true);
    this.auth.loginWithGoogle(credential).subscribe({
      next: () => void this.router.navigateByUrl(safeReturnUrl(this.returnUrl())),
      error: (e: unknown) => {
        this.submitting.set(false);
        this.serverError.set(authErrorMessage(e, this.i18n));
      },
    });
  }
}
