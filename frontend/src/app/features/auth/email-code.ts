import {
  ChangeDetectionStrategy,
  Component,
  OnDestroy,
  OnInit,
  computed,
  inject,
  input,
  signal,
} from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import type { Observable } from 'rxjs';
import type { SessionUser } from '../../core/api/models';
import { AuthService } from '../../core/auth/auth.service';
import { I18nService } from '../../core/i18n/i18n.service';
import { Button } from '../../design-system/button/button';
import { Field, FieldInput } from '../../design-system/field/field';
import { Icon } from '../../design-system/icon/icon';
import { ToastService } from '../../design-system/toast/toast';
import { authErrorMessage } from './auth-errors';
import { AuthLayout } from './auth-layout';
import { safeReturnUrl } from './login';

const RESEND_SECONDS = 60;

/**
 * Two flows that share the "emailed link or 6-digit code" mechanic:
 *  - /confirm-email          confirm the address (link from the welcome email, or code)
 *  - /confirm-email?mode=login and /login/code   passwordless sign-in
 * Opened from an email link (?token=…), it verifies immediately.
 */
@Component({
  selector: 'dp-email-code',
  imports: [ReactiveFormsModule, RouterLink, AuthLayout, Field, FieldInput, Button, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <dp-auth-layout [title]="i18n.t(isLogin() ? 'auth.code.title' : 'auth.confirm.title')"
      [subtitle]="i18n.t(isLogin() ? 'auth.code.subtitle' : 'auth.confirm.subtitle')">
      @if (verifyingLink()) {
        <div class="auth-success" role="status" aria-live="polite">
          <dp-icon name="loader" [size]="18" class="animate-spin" />
          <span>{{ i18n.t('auth.confirm.verifying') }}</span>
        </div>
      } @else {
        <form class="grid gap-5" [formGroup]="form" (ngSubmit)="primary()" novalidate>
          @if (serverError()) {
            <div class="auth-alert" role="alert">
              <dp-icon name="triangle-alert" [size]="18" />
              <span>{{ serverError() }}</span>
            </div>
          }
          @if (notice()) {
            <div class="auth-success" role="status">
              <dp-icon name="mail" [size]="18" />
              <span>{{ notice() }}</span>
            </div>
          }
          <dp-field [label]="i18n.t('auth.email')" [error]="error('email')">
            <input dpInput type="email" formControlName="email" autocomplete="email" inputmode="email" placeholder="nom@exemple.tn" />
          </dp-field>
          @if (codeStep()) {
            <dp-field [label]="i18n.t('auth.code.label')" [hint]="i18n.t('auth.code.hint')" [error]="error('code')">
              <input dpInput class="auth-code" type="text" formControlName="code" inputmode="numeric"
                autocomplete="one-time-code" maxlength="6" pattern="[0-9]*" dir="ltr" placeholder="000000" />
            </dp-field>
          }
          <button dpButton type="submit" size="lg" [block]="true" [loading]="submitting()" trailingIcon="arrow-right">
            {{ i18n.t(codeStep() ? (isLogin() ? 'auth.code.submit' : 'auth.confirm.submit') : 'auth.code.send') }}
          </button>
          @if (codeStep()) {
            <button dpButton type="button" variant="ghost" [block]="true" [disabled]="cooldown() > 0 || sending()" (click)="send()">
              {{ cooldown() > 0 ? i18n.t('auth.resendIn', { s: cooldown() }) : i18n.t('auth.resend') }}
            </button>
          }
          <p class="dp-muted m-0 text-center text-sm">
            @if (isLogin()) {
              <a routerLink="/login" class="auth-link">{{ i18n.t('auth.code.usePassword') }}</a>
            } @else if (auth.isAuthenticated()) {
              <a routerLink="/app" class="auth-link">{{ i18n.t('auth.confirm.later') }}</a>
            } @else {
              <a routerLink="/login" class="auth-link">{{ i18n.t('auth.backToLogin') }}</a>
            }
          </p>
        </form>
      }
    </dp-auth-layout>
  `,
  styleUrl: './auth.css',
})
export class EmailCode implements OnInit, OnDestroy {
  readonly token = input<string | undefined>(undefined);
  readonly mode = input<string | undefined>(undefined);
  readonly email = input<string | undefined>(undefined);
  readonly returnUrl = input<string | undefined>(undefined);
  /** Route data: true on /login/code. */
  readonly loginRoute = input<boolean>(false);

  protected readonly i18n = inject(I18nService);
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(FormBuilder);

  protected readonly isLogin = computed(() => this.loginRoute() || this.mode() === 'login');
  protected readonly verifyingLink = signal(false);
  protected readonly submitting = signal(false);
  protected readonly sending = signal(false);
  protected readonly serverError = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly cooldown = signal(0);
  /** Confirmation: a code was already emailed at sign-up, so the code field shows at once. */
  protected readonly codeStep = signal(false);
  private readonly submitted = signal(false);
  private timer: ReturnType<typeof setInterval> | null = null;

  protected readonly form = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email, Validators.maxLength(254)]],
    code: ['', [Validators.pattern(/^\d{6}$/)]],
  });
  private readonly events = toSignal(this.form.events);

  ngOnInit(): void {
    this.form.controls.email.setValue(this.email() ?? this.auth.user()?.email ?? '');
    this.codeStep.set(!this.isLogin());
    const token = this.token();
    if (token) this.verify({ token });
  }

  protected error(name: 'email' | 'code'): string | null {
    this.events();
    const c = this.form.controls[name];
    if (c.valid || !(c.touched || this.submitted())) return null;
    if (c.hasError('required')) return this.i18n.t('validation.required');
    if (name === 'email') return this.i18n.t('validation.email');
    return this.i18n.t('auth.code.invalid');
  }

  protected primary(): void {
    if (this.codeStep()) this.submitCode();
    else this.send();
  }

  protected send(): void {
    this.submitted.set(true);
    const email = this.form.controls.email;
    email.markAsTouched();
    this.serverError.set(null);
    if (email.invalid || this.sending()) return;
    this.sending.set(true);
    this.submitting.set(!this.codeStep());
    const address = email.value.trim();
    const call = this.isLogin()
      ? this.auth.requestLoginCode(address)
      : this.auth.resendConfirmation(address);
    call.subscribe({
      next: () => {
        this.sending.set(false);
        this.submitting.set(false);
        this.codeStep.set(true);
        this.notice.set(this.i18n.t('auth.code.sent', { email: address }));
        this.startCooldown();
      },
      error: (e: unknown) => {
        this.sending.set(false);
        this.submitting.set(false);
        this.serverError.set(authErrorMessage(e, this.i18n));
      },
    });
  }

  private submitCode(): void {
    this.submitted.set(true);
    this.form.markAllAsTouched();
    const code = this.form.controls.code;
    if (!code.value) code.setErrors({ required: true });
    if (this.form.invalid || this.submitting()) return;
    const { email, code: value } = this.form.getRawValue();
    this.verify({ email: email.trim(), code: value.trim() });
  }

  private verify(body: { token?: string; email?: string; code?: string }): void {
    this.serverError.set(null);
    if (body.token) this.verifyingLink.set(true);
    else this.submitting.set(true);
    const call: Observable<SessionUser> = this.isLogin()
      ? this.auth.loginWithCode(body)
      : this.auth.confirmEmail(body);
    call.subscribe({
      next: () => {
        if (!this.isLogin()) this.toast.success(this.i18n.t('auth.confirm.done'));
        void this.router.navigateByUrl(safeReturnUrl(this.returnUrl()), { replaceUrl: true });
      },
      error: (e: unknown) => {
        this.verifyingLink.set(false);
        this.submitting.set(false);
        this.codeStep.set(true);
        this.serverError.set(authErrorMessage(e, this.i18n));
      },
    });
  }

  private startCooldown(): void {
    this.cooldown.set(RESEND_SECONDS);
    if (this.timer) clearInterval(this.timer);
    this.timer = setInterval(() => {
      const next = this.cooldown() - 1;
      this.cooldown.set(Math.max(0, next));
      if (next <= 0 && this.timer) {
        clearInterval(this.timer);
        this.timer = null;
      }
    }, 1000);
  }

  ngOnDestroy(): void {
    if (this.timer) clearInterval(this.timer);
  }
}
