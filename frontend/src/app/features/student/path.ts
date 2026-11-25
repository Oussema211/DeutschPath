import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { of, switchMap } from 'rxjs';
import { CurriculumApi, ProfileApi } from '../../core/api/apis';
import type { CourseDetail, ModuleItem } from '../../core/api/models';
import { I18nService } from '../../core/i18n/i18n.service';
import { Badge, LevelBadge } from '../../design-system/badge/badge';
import { Button } from '../../design-system/button/button';
import { EmptyState } from '../../design-system/empty-state/empty-state';
import { Icon } from '../../design-system/icon/icon';
import { IllusSignpost } from '../../design-system/illustrations/illustrations';
import { LessonStateIndicator } from '../../design-system/lesson-state/lesson-state';
import { ProgressBar } from '../../design-system/progress/progress';
import { createLoader } from '../../shared/loader';
import { PageState } from '../../shared/page-state';

@Component({
  selector: 'dp-path',
  imports: [
    RouterLink,
    Badge,
    LevelBadge,
    Button,
    EmptyState,
    Icon,
    IllusSignpost,
    LessonStateIndicator,
    ProgressBar,
    PageState,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="dp-container st-page">
      <dp-page-state
        [loading]="state.loading()"
        [error]="state.error()"
        [hasData]="state.data() !== undefined"
        (retry)="state.reload()"
      >
        @if (state.data(); as c) {
          <header class="st-head dp-enter path-hero">
            <div class="path-hero__content">
              <div class="path-hero__badges">
                <span class="path-badge-quest">
                  <span class="path-pulse-gem"></span>{{ i18n.t('nav.path') }}
                </span>
                @if (c.sample) {
                  <dp-badge tone="warning" icon="info">{{ i18n.t('common.sampleContent') }}</dp-badge>
                }
              </div>
              <h1 class="dp-h1 path-hero__title" dir="auto">{{ c.title }}</h1>
              <p class="st-lede path-hero__lede">
                {{ i18n.t('path.lede', { done: c.lessons.completed, total: c.lessons.total }) }}
              </p>
            </div>
            <div class="path-hero__right">
              <div class="path-meter">
                <div class="path-meter__dial">
                  <span class="path-meter__num">{{ percent(c.lessons.completed, c.lessons.total) }}%</span>
                  <span class="path-meter__sub">{{ c.lessons.completed }}/{{ c.lessons.total }}</span>
                </div>
              </div>
              @if (c.nextLessonId) {
                <a
                  dpButton
                  size="lg"
                  variant="accent"
                  class="path-hero__cta"
                  [routerLink]="['/app/lessons', c.nextLessonId]"
                  trailingIcon="arrow-right"
                  >{{ i18n.t('path.continue') }}</a
                >
              }
            </div>
          </header>

          @for (level of c.levels; track level.id) {
            <section class="path-level" [attr.aria-labelledby]="'lvl-' + level.id">
              <div class="path-level__head">
                <div class="path-level__badge-box">
                  <dp-level-badge [level]="level.cefr" size="lg" />
                </div>
                <div class="path-level__info">
                  <h2 class="path-level__title" [id]="'lvl-' + level.id">{{ level.title }}</h2>
                  @if (level.description) {
                    <p class="path-level__desc" dir="auto">{{ level.description }}</p>
                  }
                </div>
                <div class="path-level__stats">
                  <span class="path-level__count">{{ level.lessons.completed }}/{{ level.lessons.total }}</span>
                  <span class="path-level__count-label">{{ i18n.t('module.lessons') }}</span>
                </div>
              </div>

              <ol class="path-trail">
                @for (m of modulesOf(c, level.id); track m.id) {
                  <li class="path-step">
                    @if (m.state === 'LOCKED') {
                      <div class="path-node path-node--locked" aria-disabled="true">
                        <div class="path-node__pedestal">
                          <dp-lesson-state state="locked" [size]="44" />
                        </div>
                        <div class="path-node__body">
                          <div class="path-node__header">
                            <h3 class="path-node__title" dir="auto">{{ m.title }}</h3>
                            <span class="path-node__pill path-node__pill--locked">
                              <dp-icon name="lock" [size]="12" />{{ i18n.t('path.status.locked') }}
                            </span>
                          </div>
                          <p class="path-node__hint">{{ i18n.t('path.moduleLocked') }}</p>
                        </div>
                      </div>
                    } @else {
                      <a
                        class="path-node"
                        [class.path-node--active]="m.state === 'IN_PROGRESS'"
                        [class.path-node--completed]="m.state === 'COMPLETED'"
                        [class.path-node--available]="m.state === 'AVAILABLE'"
                        [routerLink]="['/app/modules', m.id]"
                      >
                        <div class="path-node__pedestal">
                          <dp-lesson-state [state]="stateOf(m)" [size]="44" />
                          @if (m.state === 'IN_PROGRESS') {
                            <span class="path-node__beacon-ring" aria-hidden="true"></span>
                          }
                        </div>
                        <div class="path-node__body">
                          <div class="path-node__header">
                            <h3 class="path-node__title" dir="auto">{{ m.title }}</h3>
                            @if (m.state === 'IN_PROGRESS') {
                              <span class="path-node__pill path-node__pill--active">
                                <span class="path-live-dot"></span>{{ i18n.t('path.status.inProgress') }}
                              </span>
                            } @else if (m.state === 'COMPLETED') {
                              <span class="path-node__pill path-node__pill--completed">
                                <dp-icon name="check" [size]="12" />{{ i18n.t('path.status.completed') }}
                              </span>
                            }
                          </div>

                          @if (m.description) {
                            <p class="path-node__desc" dir="auto">{{ m.description }}</p>
                          }

                          <div class="path-node__meta">
                            <span class="path-node__meta-item">
                              <dp-icon name="book-open" [size]="14" />
                              {{ i18n.t('path.lessons', { done: m.lessons.completed, total: m.lessons.total }) }}
                            </span>
                            <span class="path-node__meta-item">
                              <dp-icon name="clock" [size]="14" />
                              {{ i18n.t('common.minutes', { n: m.estimatedMinutes }) }}
                            </span>
                          </div>

                          <div class="path-node__progress">
                            <dp-progress-bar
                              [value]="m.lessons.completed"
                              [max]="m.lessons.total"
                              [height]="7"
                              tone="success"
                              [label]="m.title"
                            />
                          </div>
                        </div>

                        <div class="path-node__action">
                          <span class="path-node__btn">
                            <dp-icon name="arrow-right" [size]="18" />
                          </span>
                        </div>
                      </a>
                    }
                  </li>
                }
              </ol>
            </section>
          }
        } @else {
          <div class="dp-card">
            <dp-empty-state
              [title]="i18n.t('dash.noCourse.title')"
              [message]="i18n.t('dash.noCourse.body')"
            >
              <dp-illus-signpost dpEmptyArt />
            </dp-empty-state>
          </div>
        }
      </dp-page-state>
    </div>
  `,
  styleUrls: ['./student.css', './path.css'],
})
export class PathPage {
  protected readonly i18n = inject(I18nService);
  private readonly profile = inject(ProfileApi);
  private readonly curriculum = inject(CurriculumApi);

  /** Resolves the student's course (null when no published course exists yet). */
  protected readonly state = createLoader<CourseDetail | null>(() =>
    this.profile
      .get()
      .pipe(
        switchMap((p) =>
          p.currentCourseId
            ? this.curriculum.course(p.currentCourseId)
            : this.curriculum
                .courses()
                .pipe(switchMap((cs) => (cs.length ? this.curriculum.course(cs[0].id) : of(null)))),
        ),
      ),
  );

  protected readonly empty = computed(() => this.state.data() === null);

  protected modulesOf(c: CourseDetail, levelId: string): ModuleItem[] {
    return c.modules.filter((m) => m.level.id === levelId);
  }

  protected stateOf(m: ModuleItem): 'available' | 'in_progress' | 'completed' {
    return m.state === 'COMPLETED'
      ? 'completed'
      : m.state === 'IN_PROGRESS'
        ? 'in_progress'
        : 'available';
  }

  protected percent(done: number, total: number): number {
    return total > 0 ? Math.round((done / total) * 100) : 0;
  }
}
