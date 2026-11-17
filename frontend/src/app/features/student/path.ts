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
          <header class="st-head dp-enter">
            <div>
              <p class="dp-eyebrow">{{ i18n.t('nav.path') }}</p>
              <h1 class="dp-h1" dir="auto">{{ c.title }}</h1>
              <p class="st-lede">
                {{ i18n.t('path.lede', { done: c.lessons.completed, total: c.lessons.total }) }}
              </p>
            </div>
            <div class="st-head__meta">
              @if (c.sample) {
                <dp-badge tone="warning" icon="info">{{ i18n.t('common.sampleContent') }}</dp-badge>
              }
              @if (c.nextLessonId) {
                <a
                  dpButton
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
                <dp-level-badge [level]="level.cefr" size="lg" />
                <div class="grid gap-1">
                  <h2 class="dp-h2" [id]="'lvl-' + level.id">{{ level.title }}</h2>
                  @if (level.description) {
                    <p class="dp-muted m-0" dir="auto">{{ level.description }}</p>
                  }
                </div>
                <span class="dp-muted dp-num path-level__count"
                  >{{ level.lessons.completed }}/{{ level.lessons.total }}</span
                >
              </div>
              <ol class="path-modules">
                @for (m of modulesOf(c, level.id); track m.id) {
                  <li>
                    @if (m.state === 'LOCKED') {
                      <div class="dp-card path-module path-module--locked" aria-disabled="true">
                        <dp-lesson-state state="locked" [size]="40" />
                        <div class="path-module__body">
                          <h3 class="dp-title" dir="auto">{{ m.title }}</h3>
                          <p class="dp-muted m-0 text-sm">{{ i18n.t('path.moduleLocked') }}</p>
                        </div>
                      </div>
                    } @else {
                      <a
                        class="dp-card dp-card--interactive path-module"
                        [routerLink]="['/app/modules', m.id]"
                      >
                        <dp-lesson-state [state]="stateOf(m)" [size]="40" />
                        <div class="path-module__body">
                          <h3 class="dp-title" dir="auto">{{ m.title }}</h3>
                          @if (m.description) {
                            <p class="dp-muted m-0 text-sm" dir="auto">{{ m.description }}</p>
                          }
                          <div class="path-module__meta">
                            <span
                              ><dp-icon name="book-open" [size]="14" />
                              {{
                                i18n.t('path.lessons', {
                                  done: m.lessons.completed,
                                  total: m.lessons.total,
                                })
                              }}</span
                            >
                            <span
                              ><dp-icon name="clock" [size]="14" />
                              {{ i18n.t('common.minutes', { n: m.estimatedMinutes }) }}</span
                            >
                          </div>
                          <dp-progress-bar
                            [value]="m.lessons.completed"
                            [max]="m.lessons.total"
                            [height]="6"
                            tone="success"
                            [label]="m.title"
                          />
                        </div>
                        <dp-icon name="chevron-right" class="dp-muted" />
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
}
