import { DpDatePipe } from '../../shared/formatting';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { toApiError } from '../../core/api/api-error';
import {
  AdminBillingApi,
  formatTnd,
  type AdminPaymentRequest,
  type PaymentStatus,
} from '../../core/api/billing-api';
import { AuthService } from '../../core/auth/auth.service';
import { I18nService } from '../../core/i18n/i18n.service';
import type { MessageKey } from '../../core/i18n/messages.fr';
import { Badge } from '../../design-system/badge/badge';
import { Button } from '../../design-system/button/button';
import { Icon } from '../../design-system/icon/icon';
import { ToastService } from '../../design-system/toast/toast';
import { createLoader } from '../../shared/loader';
import { PageState } from '../../shared/page-state';

type Filter = PaymentStatus | 'ALL';

/**
 * Payment review (admins): each request shows the student, the amount, the reference they typed
 * and the uploaded Flouci / D17 screenshot. Approving extends their access by the paid months.
 */
@Component({
  selector: 'dp-admin-payments',
  imports: [DpDatePipe, Badge, Button, Icon, PageState],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['../student/student.css', '../practice/practice.css', './admin.css'],
  template: `
    <div class="dp-container st-page">
      <header class="st-head">
        <div>
          <p class="dp-eyebrow">{{ i18n.t('admin.badge') }}</p>
          <h1 class="dp-h1">{{ i18n.t('admin.pay.title') }}</h1>
          <p class="st-lede">{{ i18n.t('admin.pay.lede') }}</p>
        </div>
      </header>

      @if (!isAdmin) {
        <p class="pr-notice pr-notice--warn"><dp-icon name="lock" [size]="18" />{{ i18n.t('admin.pay.adminOnly') }}</p>
      } @else {
        <div class="ap-filters" role="tablist">
          @for (f of filters; track f) {
            <button type="button" role="tab" class="ap-filter" [attr.aria-selected]="filter() === f" (click)="setFilter(f)">
              {{ i18n.t(filterKey(f)) }}
            </button>
          }
        </div>

        <dp-page-state [loading]="list.loading()" [error]="list.error()" [hasData]="!!list.data()" (retry)="list.reload()">
          @if (list.data(); as items) {
            @if (!items.length) {
              <p class="dp-muted">{{ i18n.t('admin.pay.empty') }}</p>
            }
            <div class="ap-list">
              @for (r of items; track r.id) {
                <article class="dp-card ap-item">
                  <div class="ap-item__main">
                    <div class="ap-item__who">
                      <strong>{{ r.displayName || r.email }}</strong>
                      <span class="dp-muted">{{ r.email }}</span>
                    </div>
                    <dl class="ap-facts">
                      <div><dt>{{ i18n.t('admin.pay.method') }}</dt><dd>{{ r.method === 'FLOUCI' ? 'Flouci' : 'D17' }}</dd></div>
                      <div><dt>{{ i18n.t('admin.pay.amount') }}</dt><dd>{{ tnd(r.amountMillimes) }} · {{ i18n.t('billing.months', { n: r.months }) }}</dd></div>
                      <div><dt>{{ i18n.t('admin.pay.reference') }}</dt><dd dir="ltr">{{ r.reference || '—' }}</dd></div>
                      <div><dt>{{ i18n.t('admin.pay.sent') }}</dt><dd>{{ r.createdAt | dpDate: 'datetime' }}</dd></div>
                      <div><dt>{{ i18n.t('admin.pay.access') }}</dt><dd>{{ (r.paidUntil || r.trialEndsAt) | dpDate: 'medium' }}</dd></div>
                    </dl>
                    @if (r.status !== 'PENDING') {
                      <p class="m-0">
                        <dp-badge [tone]="r.status === 'APPROVED' ? 'success' : 'danger'">{{ i18n.t(statusKey(r.status)) }}</dp-badge>
                        @if (r.adminNote) { <span class="dp-muted ap-note" dir="auto">{{ r.adminNote }}</span> }
                      </p>
                    } @else {
                      <div class="ap-review">
                        <label class="dp-sr-only" [for]="'note-' + r.id">{{ i18n.t('admin.pay.note') }}</label>
                        <input class="dp-input" [id]="'note-' + r.id" maxlength="500" [placeholder]="i18n.t('admin.pay.note')"
                               [value]="notes()[r.id] ?? ''" (input)="setNote(r.id, $any($event.target).value)" />
                        <div class="ap-review__actions">
                          <button dpButton icon="check" [loading]="busy() === r.id + ':ok'" [disabled]="!!busy()" (click)="approve(r)">
                            {{ i18n.t('admin.pay.approve') }}
                          </button>
                          <button dpButton variant="danger" icon="x" [loading]="busy() === r.id + ':no'" [disabled]="!!busy()" (click)="reject(r)">
                            {{ i18n.t('admin.pay.reject') }}
                          </button>
                        </div>
                      </div>
                    }
                  </div>
                  <div class="ap-proof">
                    @if (proofs()[r.id]; as src) {
                      <a [href]="src" target="_blank" rel="noopener" [attr.aria-label]="i18n.t('admin.pay.openProof')">
                        <img [src]="src" [alt]="i18n.t('admin.pay.proof')" />
                      </a>
                    } @else {
                      <button dpButton variant="secondary" icon="eye" (click)="loadProof(r.id)">{{ i18n.t('admin.pay.showProof') }}</button>
                    }
                  </div>
                </article>
              }
            </div>
          }
        </dp-page-state>
      }
    </div>
  `,
  styles: `
    .ap-filters { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 18px; }
    .ap-filter { padding: 8px 16px; border-radius: var(--radius-full); border: 1px solid var(--line); background: var(--surface); color: var(--ink); font: inherit; font-weight: 600; cursor: pointer; }
    .ap-filter[aria-selected='true'] { background: var(--primary); border-color: var(--primary); color: var(--primary-ink); }
    .ap-list { display: grid; gap: 16px; }
    .ap-item { display: grid; gap: 20px; padding: 22px; }
    @media (min-width: 56rem) { .ap-item { grid-template-columns: minmax(0, 1fr) 260px; } }
    .ap-item__main { display: grid; gap: 14px; align-content: start; }
    .ap-item__who { display: grid; }
    .ap-facts { display: grid; grid-template-columns: repeat(auto-fill, minmax(150px, 1fr)); gap: 10px 18px; margin: 0; }
    .ap-facts dt { font-size: var(--text-caption); color: var(--muted); text-transform: uppercase; letter-spacing: 0.06em; }
    .ap-facts dd { margin: 0; font-weight: 600; }
    .ap-review { display: grid; gap: 10px; }
    .ap-review__actions { display: flex; flex-wrap: wrap; gap: 10px; }
    .ap-note { margin-inline-start: 10px; }
    .ap-proof { display: grid; place-items: center; min-height: 160px; border-radius: var(--radius-md); background: var(--surface-2); overflow: hidden; }
    .ap-proof img { display: block; max-height: 360px; width: 100%; object-fit: contain; }
  `,
})
export class AdminPayments {
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(AdminBillingApi);
  private readonly toast = inject(ToastService);
  protected readonly isAdmin = inject(AuthService).hasRole('ADMIN');

  protected readonly filters: Filter[] = ['PENDING', 'APPROVED', 'REJECTED', 'ALL'];
  protected readonly filter = signal<Filter>('PENDING');
  protected readonly list = createLoader(() => this.api.requests(this.filter()), { immediate: this.isAdmin });
  protected readonly proofs = signal<Record<string, string>>({});
  protected readonly notes = signal<Record<string, string>>({});
  protected readonly busy = signal<string | null>(null);
  protected readonly tnd = formatTnd;
  protected readonly pendingCount = computed(() => (this.list.data() ?? []).filter((r) => r.status === 'PENDING').length);

  constructor() {
    inject(DestroyRef).onDestroy(() => Object.values(this.proofs()).forEach((u) => URL.revokeObjectURL(u)));
  }

  protected filterKey(f: Filter): MessageKey {
    return `admin.pay.filter.${f.toLowerCase()}` as MessageKey;
  }

  protected statusKey(s: PaymentStatus): MessageKey {
    return `billing.payment.${s.toLowerCase()}` as MessageKey;
  }

  protected setFilter(f: Filter): void {
    this.filter.set(f);
    this.list.reload();
  }

  protected setNote(id: string, value: string): void {
    this.notes.update((n) => ({ ...n, [id]: value }));
  }

  protected loadProof(id: string): void {
    this.api.proof(id).subscribe({
      next: (blob) => this.proofs.update((p) => ({ ...p, [id]: URL.createObjectURL(blob) })),
      error: () => this.toast.error(this.i18n.t('admin.pay.proofError')),
    });
  }

  protected approve(r: AdminPaymentRequest): void {
    this.busy.set(r.id + ':ok');
    this.api.approve(r.id, r.months, this.notes()[r.id] ?? '').subscribe({
      next: () => {
        this.busy.set(null);
        this.toast.success(this.i18n.t('admin.pay.approved'));
        this.list.reload();
      },
      error: (e: unknown) => this.fail(e),
    });
  }

  protected reject(r: AdminPaymentRequest): void {
    const note = (this.notes()[r.id] ?? '').trim();
    if (note.length < 3) {
      this.toast.error(this.i18n.t('admin.pay.noteRequired'));
      return;
    }
    this.busy.set(r.id + ':no');
    this.api.reject(r.id, note).subscribe({
      next: () => {
        this.busy.set(null);
        this.toast.success(this.i18n.t('admin.pay.rejected'));
        this.list.reload();
      },
      error: (e: unknown) => this.fail(e),
    });
  }

  private fail(e: unknown): void {
    this.busy.set(null);
    const err = toApiError(e);
    this.toast.error(err.code === 'ALREADY_REVIEWED' ? this.i18n.t('admin.pay.already') : err.message);
    this.list.reload();
  }
}
