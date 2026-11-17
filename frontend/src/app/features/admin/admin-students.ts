import { ChangeDetectionStrategy, Component, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AdminApi } from '../../core/api/apis';
import type { ProgressView } from '../../core/api/models';
import { I18nService } from '../../core/i18n/i18n.service';
import { LevelBadge } from '../../design-system/badge/badge';
import { Button } from '../../design-system/button/button';
import { Icon } from '../../design-system/icon/icon';
import { ProgressBar } from '../../design-system/progress/progress';
import { RelativeTimePipe, ShortDatePipe } from '../../shared/formatting';
import { createLoader } from '../../shared/loader';
import { PageState } from '../../shared/page-state';

@Component({
  selector: 'dp-admin-students',
  imports: [RouterLink, Button, RelativeTimePipe, PageState],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['../student/student.css', './admin.css'],
  template: `
    <div class="dp-container st-page">
      <header class="st-head">
        <div>
          <p class="dp-eyebrow">{{ i18n.t('admin.badge') }}</p>
          <h1 class="dp-h1">{{ i18n.t('admin.nav.students') }}</h1>
        </div>
      </header>
      <form class="ad-search" (submit)="$event.preventDefault(); search()">
        <label class="dp-sr-only" for="ad-q">{{ i18n.t('admin.search') }}</label>
        <input
          id="ad-q"
          class="dp-input"
          type="search"
          [value]="q()"
          (input)="q.set($any($event.target).value)"
          [placeholder]="i18n.t('admin.search')"
        />
        <button dpButton type="submit" icon="search">{{ i18n.t('admin.searchCta') }}</button>
      </form>
      <dp-page-state
        [loading]="list.loading()"
        [error]="list.error()"
        [hasData]="!!list.data()"
        (retry)="list.reload()"
      >
        @if (list.data(); as d) {
          <p class="dp-muted m-0 text-sm">{{ i18n.t('admin.students.count', { n: d.total }) }}</p>
          <div class="dp-card ad-table-wrap">
            <table class="ad-table">
              <thead>
                <tr>
                  <th>{{ i18n.t('auth.displayName') }}</th>
                  <th>{{ i18n.t('auth.email') }}</th>
                  <th>{{ i18n.t('admin.students.lastLogin') }}</th>
                  <th></th>
                </tr>
              </thead>
              <tbody>
                @for (s of d.items; track s.id) {
                  <tr>
                    <td dir="auto">{{ s.displayName }}</td>
                    <td>{{ s.email }}</td>
                    <td>{{ s.lastLoginAt ? (s.lastLoginAt | relativeTime) : '—' }}</td>
                    <td>
                      <a
                        dpButton
                        variant="ghost"
                        size="sm"
                        [routerLink]="['/admin/students', s.id]"
                        trailingIcon="chevron-right"
                        >{{ i18n.t('admin.view') }}</a
                      >
                    </td>
                  </tr>
                } @empty {
                  <tr>
                    <td colspan="4" class="dp-muted">{{ i18n.t('admin.students.none') }}</td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          @if (d.total > d.size) {
            <div class="flex gap-2">
              <button
                dpButton
                variant="secondary"
                size="sm"
                [disabled]="page() === 0"
                (click)="go(page() - 1)"
              >
                {{ i18n.t('common.back') }}
              </button>
              <button
                dpButton
                variant="secondary"
                size="sm"
                [disabled]="(page() + 1) * d.size >= d.total"
                (click)="go(page() + 1)"
              >
                {{ i18n.t('common.continue') }}
              </button>
            </div>
          }
        }
      </dp-page-state>
    </div>
  `,
})
export class AdminStudents {
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(AdminApi);
  protected readonly q = signal('');
  protected readonly page = signal(0);
  private query = '';
  protected readonly list = createLoader(() => this.api.students(this.query, this.page()));

  protected search(): void {
    this.query = this.q().trim();
    this.page.set(0);
    this.list.reload();
  }

  protected go(p: number): void {
    this.page.set(Math.max(0, p));
    this.list.reload();
  }
}

@Component({
  selector: 'dp-admin-student-detail',
  imports: [RouterLink, LevelBadge, Button, Icon, ProgressBar, ShortDatePipe, PageState],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['../student/student.css', './admin.css'],
  template: `
    <div class="dp-container st-page">
      <a
        dpButton
        variant="ghost"
        size="sm"
        routerLink="/admin"
        icon="arrow-left"
        class="justify-self-start"
        >{{ i18n.t('admin.nav.students') }}</a
      >
      <dp-page-state
        [loading]="state.loading()"
        [error]="state.error()"
        [hasData]="!!state.data()"
        (retry)="state.reload()"
      >
        @if (state.data(); as s) {
          <header class="st-head">
            <div>
              <h1 class="dp-h1" dir="auto">{{ s.displayName }}</h1>
              <p class="dp-muted m-0">
                {{ s.email }} ·
                {{
                  s.onboardingCompleted
                    ? i18n.t('admin.student.onboarded')
                    : i18n.t('admin.student.notOnboarded')
                }}
              </p>
            </div>
          </header>
          @let p = s.progress;
          <div class="st-grid">
            <section class="dp-card st-card">
              <h2 class="st-card__title">
                <dp-icon name="map" [size]="18" />{{ i18n.t('prog.overall') }}
              </h2>
              <strong class="st-big dp-num">{{ p.overall.completed }}/{{ p.overall.total }}</strong>
              @for (l of p.levels; track l.cefr) {
                <div class="flex items-center gap-2">
                  <dp-level-badge [level]="l.cefr" size="sm" /><dp-progress-bar
                    class="flex-1"
                    [value]="l.completed"
                    [max]="l.total"
                    tone="success"
                    [label]="l.title"
                  />
                </div>
              }
            </section>
            <section class="dp-card st-card">
              <h2 class="st-card__title">
                <dp-icon name="target" [size]="18" />{{ i18n.t('dash.weak.title') }}
              </h2>
              @for (w of p.weakAreas; track w.tag) {
                <p class="m-0 text-sm">
                  <strong>{{ w.label }}</strong> ·
                  {{ i18n.t('dash.weak.count', { n: w.occurrences }) }}
                </p>
              } @empty {
                <p class="dp-muted m-0">{{ i18n.t('dash.weak.empty') }}</p>
              }
            </section>
            <section class="dp-card st-card">
              <h2 class="st-card__title">
                <dp-icon name="flame" [size]="18" />{{ i18n.t('dash.streak.title') }}
              </h2>
              <strong class="st-big dp-num">{{ p.streakDays }}</strong>
              <p class="dp-muted m-0 text-sm">
                {{ i18n.t('prog.objectives') }} : {{ p.objectives.mastered }}/{{
                  p.objectives.total
                }}
              </p>
            </section>
            <section class="dp-card st-card st-card--wide">
              <h2 class="st-card__title">
                <dp-icon name="trophy" [size]="18" />{{ i18n.t('prog.checks') }}
              </h2>
              @for (a of p.assessments; track $index) {
                <p class="m-0 text-sm">
                  {{ a.title }} · <strong>{{ a.score }}%</strong> · {{ a.at | shortDate }}
                </p>
              } @empty {
                <p class="dp-muted m-0">{{ i18n.t('prog.checks.empty') }}</p>
              }
            </section>
          </div>
        }
      </dp-page-state>
    </div>
  `,
})
export class AdminStudentDetail {
  readonly id = input.required<string>();
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(AdminApi);
  protected readonly state = createLoader<{
    id: string;
    email: string;
    displayName: string;
    onboardingCompleted: boolean;
    progress: ProgressView;
  }>(() => this.api.student(this.id()), { immediate: false });

  constructor() {
    effect(() => {
      this.id();
      this.state.reload();
    });
  }
}
