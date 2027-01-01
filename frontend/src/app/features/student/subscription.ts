import { DpDatePipe } from '../../shared/formatting';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { forkJoin } from 'rxjs';
import { toApiError } from '../../core/api/api-error';
import {
  BillingApi,
  formatTnd,
  type BillingStatus,
  type PaymentMethodCode,
  type PaymentView,
} from '../../core/api/billing-api';
import { I18nService } from '../../core/i18n/i18n.service';
import type { MessageKey } from '../../core/i18n/messages.fr';
import { Badge } from '../../design-system/badge/badge';
import { Button } from '../../design-system/button/button';
import { Icon } from '../../design-system/icon/icon';
import { ToastService } from '../../design-system/toast/toast';
import { createLoader } from '../../shared/loader';
import { PageState } from '../../shared/page-state';
import { SupportContact } from '../../shared/support-contact';

const MAX_BYTES = 5 * 1024 * 1024;
const TYPES = ['image/jpeg', 'image/png', 'image/webp'];

/**
 * Trial / subscription: status, how to pay (Flouci or D17 transfer to the school's account),
 * screenshot upload for admin review, and payment history.
 */
@Component({
  selector: 'dp-subscription',
  imports: [DpDatePipe, Badge, Button, Icon, PageState, SupportContact],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['./student.css', '../practice/practice.css'],
  template: `
    <div class="dp-container st-page sb">
      <dp-page-state [loading]="state.loading()" [error]="state.error()" [hasData]="!!state.data()" (retry)="state.reload()">
        @if (state.data(); as d) {
          <header class="st-head dp-enter">
            <div>
              <p class="dp-eyebrow">{{ i18n.t('billing.eyebrow') }}</p>
              <h1 class="dp-h1">{{ i18n.t('billing.title') }}</h1>
              <p class="st-lede">{{ i18n.t('billing.lede', { price: price(d.status) }) }}</p>
            </div>
          </header>

          <!-- Status -->
          <section class="dp-card sb-status sb-status--{{ d.status.state.toLowerCase() }} dp-enter" aria-live="polite">
            <span class="sb-status__icon"><dp-icon [name]="statusIcon(d.status)" [size]="26" /></span>
            <div>
              <h2 class="dp-h3 m-0">{{ i18n.t(statusTitle(d.status)) }}</h2>
              <p class="m-0 dp-muted">
                @switch (d.status.state) {
                  @case ('TRIAL') { {{ i18n.t('billing.status.trialBody', { n: d.status.daysLeft, date: (d.status.trialEndsAt | dpDate) }) }} }
                  @case ('ACTIVE') { {{ i18n.t('billing.status.activeBody', { date: (d.status.paidUntil | dpDate) }) }} }
                  @case ('EXPIRED') { {{ i18n.t('billing.status.expiredBody') }} }
                  @case ('STAFF') { {{ i18n.t('billing.status.staffBody') }} }
                }
              </p>
            </div>
          </section>

          @if (d.status.state !== 'STAFF') {
            @if (d.status.pending; as p) {
              <section class="dp-card sb-pending dp-enter">
                <dp-icon name="clock" [size]="22" />
                <div>
                  <h2 class="dp-title m-0">{{ i18n.t('billing.pending.title') }}</h2>
                  <p class="m-0 dp-muted">
                    {{ i18n.t('billing.pending.body', { method: methodName(p.method), amount: tnd(p.amountMillimes) }) }}
                  </p>
                </div>
              </section>
            } @else if (!d.status.methods.length) {
              <p class="pr-notice" role="status"><dp-icon name="info" [size]="18" />{{ i18n.t('billing.noMethods') }}</p>
            } @else {
              <!-- How to pay -->
              <section class="dp-card sb-pay dp-enter" aria-labelledby="pay-title">
                <h2 id="pay-title" class="dp-h3">{{ i18n.t('billing.pay.title') }}</h2>
                <ol class="sb-steps">
                  <li>
                    <strong>{{ i18n.t('billing.pay.step1') }}</strong>
                    <div class="sb-methods" role="radiogroup" [attr.aria-label]="i18n.t('billing.pay.method')">
                      @for (m of d.status.methods; track m.code) {
                        <button type="button" role="radio" class="sb-method" [attr.aria-checked]="method() === m.code" (click)="method.set(m.code)">
                          <span class="sb-method__name">{{ methodName(m.code) }}</span>
                          <span class="sb-method__account" dir="ltr">{{ m.account }}</span>
                          @if (m.holder) { <span class="sb-method__holder">{{ m.holder }}</span> }
                        </button>
                      }
                    </div>
                  </li>
                  <li>
                    <strong>{{ i18n.t('billing.pay.step2') }}</strong>
                    <div class="sb-months">
                      @for (n of [1, 3, 6]; track n) {
                        <button type="button" class="sb-chip" [attr.aria-pressed]="months() === n" (click)="months.set(n)">
                          {{ i18n.t('billing.months', { n }) }} · {{ tnd(d.status.priceMillimes * n) }}
                        </button>
                      }
                    </div>
                    <p class="sb-amount">{{ i18n.t('billing.pay.send', { amount: tnd(d.status.priceMillimes * months()) }) }}</p>
                  </li>
                  <li>
                    <strong>{{ i18n.t('billing.pay.step3') }}</strong>
                    <label class="sb-drop" [class.has-file]="!!file()">
                      <input type="file" accept="image/jpeg,image/png,image/webp" (change)="pick($event)" />
                      @if (preview(); as src) {
                        <img [src]="src" [alt]="i18n.t('billing.pay.preview')" />
                      } @else {
                        <dp-icon name="file-text" [size]="28" />
                        <span>{{ i18n.t('billing.pay.drop') }}</span>
                        <small class="dp-muted">{{ i18n.t('billing.pay.formats') }}</small>
                      }
                    </label>
                    <label class="sb-label" for="sb-ref">{{ i18n.t('billing.pay.reference') }} <span class="dp-muted">({{ i18n.t('common.optional') }})</span></label>
                    <input id="sb-ref" class="dp-input" dir="ltr" maxlength="80" [value]="reference()" (input)="reference.set($any($event.target).value)" />
                  </li>
                </ol>
                @if (formError()) {
                  <p class="pr-notice pr-notice--danger" role="alert"><dp-icon name="circle-alert" [size]="18" />{{ formError() }}</p>
                }
                <p class="pr-notice" role="note"><dp-icon name="info" [size]="18" />{{ i18n.t('billing.pay.after', { months: months() }) }}</p>
                <button dpButton variant="accent" size="lg" trailingIcon="send" [loading]="sending()" [disabled]="!method() || !file()" (click)="send(d.status)">
                  {{ i18n.t('billing.pay.submit') }}
                </button>
              </section>
            }
          }

          <dp-support-contact />

          @if (d.history.length) {
            <section class="dp-card sb-history dp-enter" aria-labelledby="hist-title">
              <h2 id="hist-title" class="dp-h3">{{ i18n.t('billing.history') }}</h2>
              <ul>
                @for (p of d.history; track p.id) {
                  <li>
                    <div>
                      <strong>{{ methodName(p.method) }} · {{ tnd(p.amountMillimes) }}</strong>
                      <span class="dp-muted">{{ p.createdAt | dpDate: 'medium' }} · {{ i18n.t('billing.months', { n: p.months }) }}</span>
                      @if (p.adminNote) { <span class="sb-note" dir="auto">{{ p.adminNote }}</span> }
                    </div>
                    <dp-badge [tone]="p.status === 'APPROVED' ? 'success' : p.status === 'REJECTED' ? 'danger' : 'accent'">
                      {{ i18n.t(statusKey(p)) }}
                    </dp-badge>
                  </li>
                }
              </ul>
            </section>
          }
        }
      </dp-page-state>
    </div>
  `,
  styles: `
    .sb { display: grid; gap: 20px; max-width: 820px; }
    .sb-status { display: flex; gap: 18px; align-items: center; padding: 24px; }
    .sb-status__icon { display: grid; place-items: center; width: 56px; height: 56px; flex: none; border-radius: 18px; background: var(--primary-soft); color: var(--primary); }
    .sb-status--active .sb-status__icon, .sb-status--staff .sb-status__icon { background: var(--olive-soft); color: var(--olive); }
    .sb-status--expired { border-color: color-mix(in srgb, var(--danger) 35%, var(--line)); }
    .sb-status--expired .sb-status__icon { background: var(--danger-soft); color: var(--danger); }
    .sb-status--trial .sb-status__icon { background: var(--accent-soft); color: var(--state-progress); }
    .sb-pending { display: flex; gap: 14px; align-items: flex-start; padding: 20px; background: var(--accent-soft); border-color: color-mix(in srgb, var(--accent) 40%, var(--line)); }
    .sb-pending dp-icon { color: var(--state-progress); margin-top: 2px; }
    .sb-pay { display: grid; gap: 18px; padding: 26px; }
    .sb-steps { display: grid; gap: 22px; margin: 0; padding: 0; list-style: none; counter-reset: step; }
    .sb-steps > li { display: grid; gap: 10px; padding-inline-start: 44px; position: relative; counter-increment: step; }
    .sb-steps > li::before { content: counter(step); position: absolute; inset-inline-start: 0; top: -2px; display: grid; place-items: center; width: 30px; height: 30px; border-radius: 50%; background: var(--primary); color: var(--primary-ink); font-weight: 800; font-size: 0.9rem; }
    .sb-methods { display: grid; gap: 10px; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); }
    .sb-method { display: grid; gap: 2px; padding: 14px 16px; border-radius: var(--radius-md); border: 1.5px solid var(--line); background: var(--surface); color: var(--ink); text-align: start; cursor: pointer; font: inherit; transition: border-color var(--dur-fast) var(--ease-out), box-shadow var(--dur-fast) var(--ease-out); }
    .sb-method[aria-checked='true'] { border-color: var(--primary); box-shadow: 0 0 0 4px color-mix(in srgb, var(--primary) 14%, transparent); }
    .sb-method__name { font-weight: 800; }
    .sb-method__account { font-family: var(--font-display); font-size: 1.15rem; font-weight: 700; letter-spacing: 0.02em; }
    .sb-method__holder { color: var(--muted); font-size: var(--text-small); }
    .sb-months { display: flex; flex-wrap: wrap; gap: 8px; }
    .sb-chip { padding: 8px 14px; border-radius: var(--radius-full); border: 1px solid var(--line); background: var(--surface); color: var(--ink); font: inherit; font-weight: 600; cursor: pointer; }
    .sb-chip[aria-pressed='true'] { background: var(--primary); border-color: var(--primary); color: var(--primary-ink); }
    .sb-amount { margin: 0; font-weight: 700; }
    .sb-drop { display: grid; place-items: center; gap: 6px; min-height: 150px; padding: 18px; border: 2px dashed var(--line-strong); border-radius: var(--radius-lg); background: var(--surface-2); color: var(--muted); text-align: center; cursor: pointer; transition: border-color var(--dur-fast) var(--ease-out); }
    .sb-drop:hover, .sb-drop:focus-within { border-color: var(--primary); }
    .sb-drop input { position: absolute; width: 1px; height: 1px; opacity: 0; }
    .sb-drop img { max-height: 260px; border-radius: var(--radius-md); box-shadow: var(--shadow-2); }
    .sb-history { padding: 24px; }
    .sb-history ul { display: grid; gap: 10px; margin: 14px 0 0; padding: 0; list-style: none; }
    .sb-history li { display: flex; justify-content: space-between; gap: 12px; align-items: center; padding: 12px 0; border-top: 1px solid var(--line); }
    .sb-history li > div { display: grid; gap: 2px; }
    .sb-note { font-size: var(--text-small); color: var(--ink-soft); }
    .sb-label { font-size: var(--text-small); font-weight: 600; margin-top: 6px; }
  `,
})
export class SubscriptionPage {
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(BillingApi);
  private readonly toast = inject(ToastService);

  protected readonly state = createLoader(() => forkJoin({ status: this.api.status(), history: this.api.payments() }));
  protected readonly method = signal<PaymentMethodCode | null>(null);
  protected readonly months = signal(1);
  protected readonly reference = signal('');
  protected readonly file = signal<File | null>(null);
  protected readonly preview = signal<string | null>(null);
  protected readonly sending = signal(false);
  protected readonly formError = signal<string | null>(null);
  protected readonly dateLocale = computed(() => (this.i18n.locale() === 'ar' ? 'ar-TN' : this.i18n.locale()));

  protected readonly tnd = formatTnd;

  protected price(s: BillingStatus): string {
    return formatTnd(s.priceMillimes);
  }

  protected methodName(code: PaymentMethodCode): string {
    return code === 'FLOUCI' ? 'Flouci' : 'D17';
  }

  protected statusIcon(s: BillingStatus) {
    return s.state === 'EXPIRED' ? ('lock' as const) : s.state === 'TRIAL' ? ('clock' as const) : ('circle-check' as const);
  }

  protected statusTitle(s: BillingStatus): MessageKey {
    return `billing.status.${s.state.toLowerCase()}` as MessageKey;
  }

  protected statusKey(p: PaymentView): MessageKey {
    return `billing.payment.${p.status.toLowerCase()}` as MessageKey;
  }

  protected pick(event: Event): void {
    this.formError.set(null);
    const input = event.target as HTMLInputElement;
    const f = input.files?.[0] ?? null;
    if (!f) return;
    if (!TYPES.includes(f.type)) {
      this.formError.set(this.i18n.t('billing.error.format'));
      return;
    }
    if (f.size > MAX_BYTES) {
      this.formError.set(this.i18n.t('billing.error.size'));
      return;
    }
    const old = this.preview();
    if (old) URL.revokeObjectURL(old);
    this.file.set(f);
    this.preview.set(URL.createObjectURL(f));
  }

  protected send(status: BillingStatus): void {
    const m = this.method();
    const f = this.file();
    if (!m || !f) return;
    if (!status.methods.some((x) => x.code === m)) return;
    this.sending.set(true);
    this.formError.set(null);
    this.api.submit(m, this.months(), this.reference(), f).subscribe({
      next: () => {
        this.sending.set(false);
        this.toast.success(this.i18n.t('billing.pay.sent'));
        this.file.set(null);
        this.preview.set(null);
        this.state.reload();
      },
      error: (e: unknown) => {
        this.sending.set(false);
        const err = toApiError(e);
        const map: Record<string, MessageKey> = {
          PAYMENT_PENDING: 'billing.error.pending',
          INVALID_PROOF: 'billing.error.format',
          PROOF_TOO_LARGE: 'billing.error.size',
        };
        this.formError.set(this.i18n.t(map[err.code] ?? 'billing.error.generic'));
      },
    });
  }
}
