import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import {
  AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { I18nService } from '../../core/i18n/i18n.service';
import { Button } from '../../design-system/button/button';
import { Field, FieldInput } from '../../design-system/field/field';
import { Icon } from '../../design-system/icon/icon';
import { ToastService } from '../../design-system/toast/toast';
import { authErrorMessage } from './auth-errors';
import { AuthLayout } from './auth-layout';
import { passwordPolicy } from './register';

function sameAsPassword(c: AbstractControl): ValidationErrors | null {
  const pw = c.parent?.get('password')?.value;
  return c.value && pw !== c.value ? { mismatch: true } : null;
}

@Component({
  selector: 'dp-reset-password',
  imports: [ReactiveFormsModule, RouterLink, AuthLayout, Field, FieldInput, Button, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <dp-auth-layout [title]="i18n.t('auth.reset.title')" [subtitle]="i18n.t('auth.reset.subtitle')">
      @if (!token()) {
        <div class="grid gap-5">
          <div class="auth-alert" role="alert">
            <dp-icon name="triangle-alert" [size]="18" />
            <span>{{ i18n.t('auth.error.badCode') }}</span>
          </div>
          <a routerLink="/forgot-password" class="auth-link text-center">{{ i18n.t('auth.forgot.again') }}</a>
        </div>
      } @else {
        <form class="grid gap-5" [formGroup]="form" (ngSubmit)="submit()" novalidate>
          @if (serverError()) {
            <div class="auth-alert" role="alert">
              <dp-icon name="triangle-alert" [size]="18" />
              <span>{{ serverError() }}</span>
            </div>
            @if (linkExpired()) {
              <a routerLink="/forgot-password" class="auth-link">{{ i18n.t('auth.forgot.again') }}</a>
            }
          }
          <dp-field [label]="i18n.t('auth.newPassword')" [hint]="i18n.t('auth.passwordHint')" [error]="error('password')">
            <div class="relative">
              <input dpInput [type]="show() ? 'text' : 'password'" formControlName="password" autocomplete="new-password" class="!pe-12" />
              <button type="button" class="auth-eye" (click)="show.set(!show())"
                [attr.aria-label]="i18n.t(show() ? 'auth.hidePassword' : 'auth.showPassword')" [attr.aria-pressed]="show()">
                <dp-icon [name]="show() ? 'eye-off' : 'eye'" [size]="18" />
              </button>
            </div>
          </dp-field>
          <dp-field [label]="i18n.t('auth.confirmPassword')" [error]="error('confirm')">
            <input dpInput [type]="show() ? 'text' : 'password'" formControlName="confirm" autocomplete="new-password" />
          </dp-field>
          <button dpButton type="submit" size="lg" [block]="true" [loading]="submitting()" trailingIcon="arrow-right">
            {{ i18n.t('auth.reset.submit') }}
          </button>
        </form>
      }
    </dp-auth-layout>
  `,
  styleUrl: './auth.css',
})
export class ResetPassword {
  /** From the emailed link: /reset-password?token=… */
  readonly token = input<string | undefined>(undefined);

  protected readonly i18n = inject(I18nService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(FormBuilder);

  protected readonly show = signal(false);
  protected readonly submitting = signal(false);
  protected readonly serverError = signal<string | null>(null);
  protected readonly linkExpired = signal(false);
  private readonly submitted = signal(false);

  protected readonly form = this.fb.nonNullable.group({
    password: ['', [Validators.required, passwordPolicy]],
    confirm: ['', [Validators.required, sameAsPassword]],
  });
  private readonly events = toSignal(this.form.events);

  constructor() {
    this.form.controls.password.valueChanges.subscribe(() =>
      this.form.controls.confirm.updateValueAndValidity({ emitEvent: false }),
    );
  }

  protected error(name: 'password' | 'confirm'): string | null {
    this.events();
    const c = this.form.controls[name];
    if (c.valid || !(c.touched || this.submitted())) return null;
    if (c.hasError('required')) return this.i18n.t('validation.required');
    if (c.hasError('passwordLength')) return this.i18n.t('validation.passwordLength');
    if (c.hasError('passwordMix')) return this.i18n.t('validation.passwordMix');
    if (c.hasError('mismatch')) return this.i18n.t('validation.passwordMismatch');
    return this.i18n.t('validation.invalid');
  }

  protected submit(): void {
    this.submitted.set(true);
    this.form.markAllAsTouched();
    this.serverError.set(null);
    const token = this.token();
    if (!token || this.form.invalid || this.submitting()) return;
    this.submitting.set(true);
    this.auth.resetPassword(token, this.form.getRawValue().password).subscribe({
      next: () => {
        this.toast.success(this.i18n.t('auth.reset.done'));
        void this.router.navigateByUrl('/app', { replaceUrl: true });
      },
      error: (e: unknown) => {
        this.submitting.set(false);
        const msg = authErrorMessage(e, this.i18n);
        this.linkExpired.set(msg === this.i18n.t('auth.error.badCode'));
        this.serverError.set(msg);
      },
    });
  }
}
