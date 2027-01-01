import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { environment } from '../../../environments/environment';
import { AuthService } from '../../core/auth/auth.service';
import { I18nService } from '../../core/i18n/i18n.service';
import { Button } from '../../design-system/button/button';
import { ProgressBar } from '../../design-system/progress/progress';
import { ToastService } from '../../design-system/toast/toast';
import { createLoader } from '../../shared/loader';
import { PageState } from '../../shared/page-state';
import { aiErrorMessage } from '../practice/ai-errors';

interface FeatureUsage {
  feature: string;
  requests: number;
  inputTokens: number;
  outputTokens: number;
  audioSeconds: number;
  characters: number;
  students: number;
  estimatedUsd: number;
}

interface UsageReport {
  from: string;
  provider: string;
  model: string | null;
  lightModel: string | null;
  tutorProvider: string;
  monthlyTokenBudget: number;
  tokensUsed: number;
  budgetUsedPercent: number;
  activeStudents: number;
  estimatedUsd: number;
  estimatedUsdPerActiveStudent: number;
  features: FeatureUsage[];
  /** Shared free allowance today; empty with a paid key. */
  freeToday?: { model: string; used: number; limit: number }[];
}

/** This month's AI usage and estimated cost, plus a one-call provider check (admins). */
@Component({
  selector: 'dp-admin-ai',
  imports: [Button, ProgressBar, PageState],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['../student/student.css', './admin.css'],
  template: `
    <div class="dp-container st-page">
      <header class="st-head">
        <div>
          <p class="dp-eyebrow">{{ i18n.t('admin.badge') }}</p>
          <h1 class="dp-h1">{{ i18n.t('admin.nav.ai') }}</h1>
          <p class="st-lede">{{ i18n.t('admin.ai.lede') }}</p>
        </div>
        @if (isAdmin) {
          <button dpButton variant="secondary" icon="check" [loading]="checking()" (click)="check()">{{ i18n.t('admin.ai.check') }}</button>
        }
      </header>
      <dp-page-state [loading]="report.loading()" [error]="report.error()" [hasData]="!!report.data()" (retry)="report.reload()">
        @if (report.data(); as r) {
          <div class="st-grid">
            <section class="dp-card st-card">
              <h2 class="st-card__title">{{ i18n.t('admin.ai.cost') }}</h2>
              <strong class="st-big dp-num">\${{ r.estimatedUsd.toFixed(2) }}</strong>
              <span class="dp-muted">{{ i18n.t('admin.ai.perStudent', { usd: r.estimatedUsdPerActiveStudent.toFixed(3), n: r.activeStudents }) }}</span>
            </section>
            <section class="dp-card st-card">
              <h2 class="st-card__title">{{ i18n.t('admin.ai.budget') }}</h2>
              <dp-progress-bar [value]="r.budgetUsedPercent" [max]="100" [label]="i18n.t('admin.ai.budget')" />
              <span class="dp-muted dp-num">{{ i18n.formatNumber(r.tokensUsed) }} / {{ i18n.formatNumber(r.monthlyTokenBudget) }} tokens</span>
            </section>
            <section class="dp-card st-card">
              <h2 class="st-card__title">{{ i18n.t('admin.ai.provider') }}</h2>
              <span><strong>{{ r.provider }}</strong> · {{ r.model ?? '—' }}</span>
              <span class="dp-muted">{{ i18n.t('admin.ai.light') }} {{ r.lightModel ?? '—' }} · {{ i18n.t('admin.ai.tutor') }} {{ r.tutorProvider }}</span>
            </section>
            @if (r.freeToday?.length) {
              <section class="dp-card st-card">
                <h2 class="st-card__title">{{ i18n.t('admin.ai.free') }}</h2>
                @for (m of r.freeToday; track m.model) {
                  <span class="dp-num">{{ m.model }}: {{ m.used }} / {{ m.limit }}</span>
                  <dp-progress-bar [value]="m.used" [max]="m.limit" [label]="m.model" />
                }
                <span class="dp-muted text-sm">{{ i18n.t('admin.ai.freeNote') }}</span>
              </section>
            }
          </div>
          <div class="dp-card ad-table-wrap">
            <table class="ad-table">
              <thead>
                <tr>
                  <th>{{ i18n.t('admin.ai.feature') }}</th>
                  <th>{{ i18n.t('admin.ai.requests') }}</th>
                  <th>{{ i18n.t('admin.ai.tokensIn') }}</th>
                  <th>{{ i18n.t('admin.ai.tokensOut') }}</th>
                  <th>{{ i18n.t('admin.ai.audio') }}</th>
                  <th>{{ i18n.t('admin.ai.characters') }}</th>
                  <th>{{ i18n.t('admin.ai.students') }}</th>
                  <th>USD</th>
                </tr>
              </thead>
              <tbody>
                @for (f of r.features; track f.feature) {
                  <tr>
                    <td>{{ f.feature }}</td>
                    <td class="dp-num">{{ i18n.formatNumber(f.requests) }}</td>
                    <td class="dp-num">{{ i18n.formatNumber(f.inputTokens) }}</td>
                    <td class="dp-num">{{ i18n.formatNumber(f.outputTokens) }}</td>
                    <td class="dp-num">{{ f.audioSeconds }}</td>
                    <td class="dp-num">{{ i18n.formatNumber(f.characters) }}</td>
                    <td class="dp-num">{{ f.students }}</td>
                    <td class="dp-num">{{ f.estimatedUsd.toFixed(4) }}</td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <p class="dp-muted text-sm m-0">{{ i18n.t('admin.ai.note', { from: r.from }) }}</p>
        }
      </dp-page-state>
    </div>
  `,
})
export class AdminAi {
  protected readonly i18n = inject(I18nService);
  private readonly http = inject(HttpClient);
  private readonly toast = inject(ToastService);
  protected readonly isAdmin = inject(AuthService).hasRole('ADMIN');
  protected readonly checking = signal(false);

  protected readonly report = createLoader(() => this.http.get<UsageReport>(`${environment.apiBaseUrl}/admin/ai/usage`));

  protected check(): void {
    this.checking.set(true);
    this.http.post<{ ok: boolean; model: string }>(`${environment.apiBaseUrl}/admin/ai/check`, {}).subscribe({
      next: (r) => {
        this.checking.set(false);
        if (r.ok) this.toast.success(this.i18n.t('admin.ai.checkOk', { model: r.model }));
        else this.toast.error(this.i18n.t('admin.ai.checkBad'));
        this.report.reload();
      },
      error: (e: unknown) => {
        this.checking.set(false);
        this.toast.error(aiErrorMessage(e, this.i18n));
      },
    });
  }
}
