import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { I18nService } from '../../core/i18n/i18n.service';
import { Button } from '../../design-system/button/button';
import { Field, FieldInput } from '../../design-system/field/field';
import { Icon } from '../../design-system/icon/icon';
import { authErrorMessage } from './auth-errors';
import { AuthLayout } from './auth-layout';

@Component({
  selector: 'dp-forgot-password',
  imports: [ReactiveFormsModule, RouterLink, AuthLayout, Field, FieldInput, Button, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <dp-auth-layout [title]="i18n.t('auth.forgot.title')" [subtitle]="i18n.t('auth.forgot.subtitle')">
      @if (sentTo()) {
        <div class="grid gap-5">
          <div class="auth-success" role="status">
            <dp-icon name="mail" [size]="18" />
            <span>{{ i18n.t('auth.forgot.sent', { email: sentTo()! }) }}</span>
          </div>
          <p class="dp-muted m-0 text-sm">{{ i18n.t('auth.checkSpam') }}</p>
          <button dpButton variant="secondary" [block]="true" [loading]="submitting()" (click)="submit()">
            {{ i18n.t('auth.resend') }}
          </button>
          <a routerLink="/login" class="auth-link text-center">{{ i18n.t('auth.backToLogin') }}</a>
        </div>
      } @else {
        <form class="grid gap-5" [formGroup]="form" (ngSubmit)="submit()" novalidate>
          @if (serverError()) {
            <div class="auth-alert" role="alert">
              <dp-icon name="triangle-alert" [size]="18" />
              <span>{{ serverError() }}</span>
            </div>
          }
          <dp-field [label]="i18n.t('auth.email')" [error]="emailError()">
            <input dpInput type="email" formControlName="email" autocomplete="email" inputmode="email" placeholder="nom@exemple.tn" />
          </dp-field>
          <button dpButton type="submit" size="lg" [block]="true" [loading]="submitting()" trailingIcon="arrow-right">
            {{ i18n.t('auth.forgot.submit') }}
          </button>
          <a routerLink="/login" class="auth-link text-center">{{ i18n.t('auth.backToLogin') }}</a>
        </form>
      }
    </dp-auth-layout>
  `,
  styleUrl: './auth.css',
})
export class ForgotPassword {
  protected readonly i18n = inject(I18nService);
  private readonly auth = inject(AuthService);
  private readonly fb = inject(FormBuilder);

  protected readonly submitting = signal(false);
  protected readonly serverError = signal<string | null>(null);
  protected readonly sentTo = signal<string | null>(null);
  private readonly submitted = signal(false);

  protected readonly form = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email, Validators.maxLength(254)]],
  });
  private readonly events = toSignal(this.form.events);

  protected emailError(): string | null {
    this.events();
    const c = this.form.controls.email;
    if (c.valid || !(c.touched || this.submitted())) return null;
    return c.hasError('required') ? this.i18n.t('validation.required') : this.i18n.t('validation.email');
  }

  protected submit(): void {
    this.submitted.set(true);
    this.form.markAllAsTouched();
    this.serverError.set(null);
    if (this.form.invalid || this.submitting()) return;
    this.submitting.set(true);
    const email = this.form.getRawValue().email.trim();
    this.auth.forgotPassword(email).subscribe({
      next: () => {
        this.submitting.set(false);
        this.sentTo.set(email);
      },
      error: (e: unknown) => {
        this.submitting.set(false);
        this.serverError.set(authErrorMessage(e, this.i18n));
      },
    });
  }
}
