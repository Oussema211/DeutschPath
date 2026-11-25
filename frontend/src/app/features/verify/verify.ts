import { DpDatePipe } from '../../shared/formatting';
import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { CertificateApi, type CertificateVerification } from '../../core/api/billing-api';
import { I18nService } from '../../core/i18n/i18n.service';
import { Logo } from '../../design-system/brand/logo';
import { Button } from '../../design-system/button/button';
import { Icon } from '../../design-system/icon/icon';

/** Public certificate check: /verify/CODE (no account needed). */
@Component({
  selector: 'dp-verify',
  imports: [DpDatePipe, RouterLink, Logo, Button, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="vf dp-grain">
      <div class="dp-aurora" aria-hidden="true"><i></i><i></i><i></i></div>
      <main class="vf__card dp-enter" id="main">
        <a routerLink="/" class="vf__logo" aria-label="DeutschPath"><dp-logo [height]="34" /></a>
        <h1 class="dp-h2">{{ i18n.t('certVerify.title') }}</h1>
        <p class="dp-muted">{{ i18n.t('certVerify.lede') }}</p>
        <form class="vf__form" (submit)="$event.preventDefault(); check(input.value)">
          <label class="dp-sr-only" for="vf-code">{{ i18n.t('certVerify.code') }}</label>
          <input #input id="vf-code" class="dp-input vf__input" dir="ltr" maxlength="10" autocomplete="off"
                 [placeholder]="'ABCD234XYZ'" [value]="code() ?? ''" />
          <button dpButton type="submit" [loading]="loading()">{{ i18n.t('certVerify.check') }}</button>
        </form>

        @if (result(); as r) {
          @if (r.valid) {
            <section class="vf__result vf__result--ok" role="status">
              <dp-icon name="circle-check" [size]="28" />
              <div>
                <strong>{{ i18n.t('certVerify.valid') }}</strong>
                <p class="m-0">{{ i18n.t('certVerify.validBody', { name: r.holderName ?? '', level: r.cefr ?? '', score: r.scorePercent }) }}</p>
                <p class="m-0 dp-muted">{{ r.issuedAt | dpDate }}</p>
              </div>
            </section>
          } @else {
            <section class="vf__result vf__result--bad" role="status">
              <dp-icon name="circle-alert" [size]="28" />
              <div><strong>{{ i18n.t('certVerify.invalid') }}</strong><p class="m-0">{{ i18n.t('certVerify.invalidBody') }}</p></div>
            </section>
          }
          <p class="vf__note">{{ i18n.t('cert.disclaimer') }}</p>
        }
      </main>
    </div>
  `,
  styles: `
    .vf { position: relative; min-height: 100dvh; display: grid; place-items: center; padding: 24px 16px; background: var(--paper); overflow: hidden; }
    .vf__card { position: relative; z-index: 1; width: 100%; max-width: 520px; display: grid; gap: 14px; padding: 32px; border-radius: var(--radius-xl);
      background: color-mix(in srgb, var(--surface) 90%, transparent); border: 1px solid var(--line); box-shadow: var(--shadow-3); backdrop-filter: blur(16px); }
    .vf__logo { justify-self: start; }
    .vf__form { display: flex; gap: 10px; }
    .vf__input { flex: 1; font-family: var(--font-display); font-size: 1.2rem; letter-spacing: 0.2em; text-transform: uppercase; }
    .vf__result { display: flex; gap: 14px; align-items: flex-start; padding: 18px; border-radius: var(--radius-lg); }
    .vf__result--ok { background: var(--olive-soft); color: var(--ink); border: 1px solid color-mix(in srgb, var(--olive) 35%, transparent); }
    .vf__result--ok dp-icon { color: var(--olive); }
    .vf__result--bad { background: var(--danger-soft); color: var(--ink); border: 1px solid color-mix(in srgb, var(--danger) 35%, transparent); }
    .vf__result--bad dp-icon { color: var(--danger); }
    .vf__note { margin: 0; color: var(--muted); font-size: var(--text-caption); }
  `,
})
export class VerifyPage {
  readonly code = input<string | undefined>(undefined);
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(CertificateApi);
  private readonly router = inject(Router);
  protected readonly result = signal<CertificateVerification | null>(null);
  protected readonly loading = signal(false);
  protected readonly dateLocale = computed(() => (this.i18n.locale() === 'ar' ? 'ar-TN' : this.i18n.locale()));

  constructor() {
    effect(() => {
      const c = this.code();
      if (c) this.run(c);
    });
  }

  protected check(value: string): void {
    const c = value.trim().toUpperCase();
    if (!c) return;
    void this.router.navigate(['/verify', c]);
  }

  private run(code: string): void {
    this.loading.set(true);
    this.api.verify(code.toUpperCase()).subscribe({
      next: (r) => {
        this.result.set(r);
        this.loading.set(false);
      },
      error: () => {
        this.result.set({ valid: false, cefr: null, holderName: null, scorePercent: 0, issuedAt: null });
        this.loading.set(false);
      },
    });
  }
}
