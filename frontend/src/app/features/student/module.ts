import { ChangeDetectionStrategy, Component, effect, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { CurriculumApi } from '../../core/api/apis';
import type { ModuleLessons } from '../../core/api/models';
import { I18nService } from '../../core/i18n/i18n.service';
import { LevelBadge } from '../../design-system/badge/badge';
import { Button } from '../../design-system/button/button';
import { LessonRow } from '../../design-system/lesson-row/lesson-row';
import { ProgressBar } from '../../design-system/progress/progress';
import { createLoader } from '../../shared/loader';
import { PageState } from '../../shared/page-state';

@Component({
  selector: 'dp-module-page',
  imports: [RouterLink, LevelBadge, Button, LessonRow, ProgressBar, PageState],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="dp-container st-page">
      <a
        dpButton
        variant="ghost"
        size="sm"
        routerLink="/app/path"
        icon="arrow-left"
        class="justify-self-start"
        >{{ i18n.t('nav.path') }}</a
      >
      <dp-page-state
        [loading]="state.loading()"
        [error]="state.error()"
        [hasData]="!!state.data()"
        (retry)="state.reload()"
      >
        @if (state.data(); as d) {
          <header class="dp-card mod-head dp-enter">
            <dp-level-badge [level]="d.module.level.cefr" size="lg" />
            <div class="grid flex-1 gap-2">
              <p class="dp-eyebrow m-0">{{ d.module.level.title }}</p>
              <h1 class="dp-h1" dir="auto">{{ d.module.title }}</h1>
              @if (d.module.description) {
                <p class="dp-muted m-0" dir="auto">{{ d.module.description }}</p>
              }
              <div class="mod-progress">
                <dp-progress-bar
                  [value]="d.module.lessons.completed"
                  [max]="d.module.lessons.total"
                  tone="success"
                  [label]="i18n.t('progress.label')"
                />
                <span class="dp-num dp-muted text-sm">{{
                  i18n.t('path.lessons', {
                    done: d.module.lessons.completed,
                    total: d.module.lessons.total,
                  })
                }}</span>
              </div>
            </div>
          </header>
          <section aria-labelledby="mod-lessons">
            <h2 id="mod-lessons" class="dp-h3 st-section-title">{{ i18n.t('module.lessons') }}</h2>
            <div class="dp-card mt-3 p-2">
              @for (l of d.lessons; track l.id) {
                <dp-lesson-row
                  [title]="l.title"
                  [state]="rowState(l.state)"
                  [durationMin]="l.estimatedMinutes"
                  [subtitle]="
                    (l.kind === 'EXAM' ? i18n.t('exam.row') + (l.bestScore != null ? ' · ' : '') : '') +
                    (l.bestScore != null ? i18n.t('module.bestScore', { n: l.bestScore }) : '')
                  "
                  [route]="l.state === 'LOCKED' ? null : ['/app/lessons', l.id]"
                  [current]="l.next"
                />
              }
            </div>
          </section>
        }
      </dp-page-state>
    </div>
  `,
  styleUrl: './student.css',
  styles: `
    .mod-head {
      display: flex;
      flex-wrap: wrap;
      gap: 20px;
      align-items: flex-start;
      padding: 24px;
    }
    .mod-progress {
      display: grid;
      grid-template-columns: 1fr auto;
      gap: 12px;
      align-items: center;
      max-width: 420px;
      margin-top: 8px;
    }
  `,
})
export class ModulePage {
  readonly id = input.required<string>();
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(CurriculumApi);
  protected readonly state = createLoader<ModuleLessons>(() => this.api.moduleLessons(this.id()), {
    immediate: false,
  });

  constructor() {
    effect(() => {
      this.id();
      this.state.reload();
    });
  }

  protected rowState(s: string): 'locked' | 'available' | 'in_progress' | 'completed' {
    return s === 'LOCKED'
      ? 'locked'
      : s === 'IN_PROGRESS'
        ? 'in_progress'
        : s === 'COMPLETED'
          ? 'completed'
          : 'available';
  }
}
