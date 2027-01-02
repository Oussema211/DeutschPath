import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { toApiError } from '../../core/api/api-error';
import { MockExamApi } from '../../core/api/mock-exam-api';
import type { ExamModuleSummary, ExamSkill, MockExamSummary } from '../../core/api/mock-exam-api';
import { I18nService } from '../../core/i18n/i18n.service';
import type { MessageKey } from '../../core/i18n/messages.fr';
import { Badge, LevelBadge } from '../../design-system/badge/badge';
import { Button } from '../../design-system/button/button';
import { Icon } from '../../design-system/icon/icon';
import type { IconName } from '../../design-system/icon/icon.registry';
import { ToastService } from '../../design-system/toast/toast';
import { createLoader } from '../../shared/loader';
import { PageState } from '../../shared/page-state';
import { badgeLevel } from '../practice/levels';

export const SKILL_ICON: Record<ExamSkill, IconName> = {
  LESEN: 'book-open',
  HOEREN: 'ear',
  SCHREIBEN: 'pen-line',
  SPRECHEN: 'mic',
};

/** Mock exams: four modules each, taken one by one, with the best result of every module. */
@Component({
  selector: 'dp-exams',
  imports: [RouterLink, Badge, LevelBadge, Button, Icon, PageState],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['../student/student.css', '../practice/practice.css', './exam.css'],
  template: `
    <div class="dp-container st-page">
      <dp-page-state [loading]="exams.loading()" [error]="exams.error()" [hasData]="!!exams.data()" (retry)="exams.reload()">
        <header class="st-head dp-enter">
          <div>
            <p class="dp-eyebrow"><a routerLink="/app/practice">{{ i18n.t('nav.practice') }}</a></p>
            <h1 class="dp-h1">{{ i18n.t('mock.title') }}</h1>
            <p class="st-lede">{{ i18n.t('mock.lede') }}</p>
          </div>
        </header>
        <p class="pr-notice"><dp-icon name="info" [size]="18" />{{ i18n.t('mock.notOfficial') }}</p>

        <div class="mx-list">
          @for (e of exams.data(); track e.slug) {
            <section class="dp-card pr-panel" [attr.aria-labelledby]="'mx-' + e.slug">
              <div class="pr-row pr-row--between">
                <h2 class="dp-h3" [id]="'mx-' + e.slug">{{ e.title[i18n.locale()] }}</h2>
                <div class="pr-row">
                  @if (e.passed) { <dp-badge tone="success" icon="circle-check">{{ i18n.t('mock.passedAll') }}</dp-badge> }
                  <dp-level-badge [level]="level(e.cefr)" size="sm" />
                </div>
              </div>
              <ul class="mx-modules">
                @for (m of e.modules; track m.skill) {
                  <li class="mx-module">
                    <div class="mx-module__row">
                      <span class="mx-module__name">
                        <dp-icon [name]="icons[m.skill]" [size]="18" />{{ i18n.t(name(m.skill)) }}
                        <span class="pr-muted">{{ i18n.t('mock.minutes', { n: m.minutes }) }}</span>
                      </span>
                      <div class="pr-row">
                        @if (m.best !== undefined) {
                          <dp-badge [tone]="m.best >= 60 ? 'success' : 'warning'">
                            {{ i18n.t(m.bestSelfAssessed ? 'mock.bestSelf' : 'mock.best', { n: m.best }) }}
                          </dp-badge>
                        }
                        @if (m.state === 'RUNNING' || m.state === 'GRADING') {
                          <a dpButton size="sm" icon="play" [routerLink]="['/app/exams', m.sittingId]">{{ i18n.t('mock.continue') }}</a>
                        } @else {
                          @if (m.sittingId) {
                            <a dpButton size="sm" variant="ghost" icon="eye" [routerLink]="['/app/exams', m.sittingId]">{{ i18n.t('mock.seeResult') }}</a>
                          }
                          <button dpButton size="sm" type="button" [variant]="m.sittingId ? 'secondary' : 'primary'"
                                  [attr.aria-expanded]="asking() === e.slug + m.skill"
                                  (click)="asking.set(asking() === e.slug + m.skill ? null : e.slug + m.skill)">
                            {{ i18n.t(m.sittingId ? 'mock.again' : 'mock.start') }}
                          </button>
                        }
                      </div>
                    </div>
                    @if (asking() === e.slug + m.skill) {
                      <div class="pr-row pr-row--between" role="group" [attr.aria-label]="i18n.t(name(m.skill))">
                        <span>{{ i18n.t(ready(m), { n: m.minutes }) }}</span>
                        <button dpButton size="sm" type="button" icon="play" [loading]="starting()" (click)="start(e, m)">{{ i18n.t('mock.go') }}</button>
                      </div>
                    }
                  </li>
                }
              </ul>
            </section>
          }
        </div>
        <p class="dp-muted">{{ i18n.t('mock.rule') }}</p>
      </dp-page-state>
    </div>
  `,
})
export class ExamsPage {
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(MockExamApi);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);

  protected readonly exams = createLoader(() => this.api.list());
  protected readonly asking = signal<string | null>(null);
  protected readonly starting = signal(false);
  protected readonly icons = SKILL_ICON;
  protected readonly level = badgeLevel;

  protected name(s: ExamSkill): MessageKey {
    return ('mock.skill.' + s) as MessageKey;
  }

  protected ready(m: ExamModuleSummary): MessageKey {
    return m.skill === 'SPRECHEN' ? 'mock.readySpeaking' : m.skill === 'HOEREN' ? 'mock.readyListening' : 'mock.ready';
  }

  protected start(e: MockExamSummary, m: ExamModuleSummary): void {
    if (this.starting()) return;
    this.starting.set(true);
    this.api.start(e.slug, m.skill).subscribe({
      next: (s) => void this.router.navigate(['/app/exams', s.id]),
      error: (err: unknown) => {
        this.starting.set(false);
        // 402 (no subscription) is handled by the auth interceptor.
        if (toApiError(err).status !== 402) this.toast.error(this.i18n.t('error.genericBody'));
      },
    });
  }
}
