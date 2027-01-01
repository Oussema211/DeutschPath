import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ProgressApi } from '../../core/api/apis';
import type { ActivityItem } from '../../core/api/models';
import { I18nService } from '../../core/i18n/i18n.service';
import type { MessageKey } from '../../core/i18n/messages.fr';
import { Badge, LevelBadge } from '../../design-system/badge/badge';
import { Button } from '../../design-system/button/button';
import { EmptyState } from '../../design-system/empty-state/empty-state';
import { Icon } from '../../design-system/icon/icon';
import type { IconName } from '../../design-system/icon/icon.registry';
import { IllusCardsDone, IllusSignpost } from '../../design-system/illustrations/illustrations';
import { NextUpCard } from '../../design-system/next-up-card/next-up-card';
import { ProgressBar, ProgressRing } from '../../design-system/progress/progress';
import { RelativeTimePipe } from '../../shared/formatting';
import { createLoader } from '../../shared/loader';
import { PageState } from '../../shared/page-state';
import { StudyTimeCard } from './study-time-card';

const ACTIVITY: Record<string, { icon: IconName; key: MessageKey }> = {
  LESSON_COMPLETED: { icon: 'circle-check', key: 'activity.LESSON_COMPLETED' },
  LESSON_STARTED: { icon: 'play', key: 'activity.LESSON_STARTED' },
  ASSESSMENT_PASSED: { icon: 'trophy', key: 'activity.ASSESSMENT_PASSED' },
  ASSESSMENT_FAILED: { icon: 'rotate-ccw', key: 'activity.ASSESSMENT_FAILED' },
  REVISION_COMPLETED: { icon: 'layers', key: 'activity.REVISION_COMPLETED' },
};

@Component({
  selector: 'dp-dashboard',
  imports: [
    RouterLink,
    Badge,
    LevelBadge,
    Button,
    EmptyState,
    Icon,
    IllusCardsDone,
    IllusSignpost,
    NextUpCard,
    ProgressBar,
    ProgressRing,
    RelativeTimePipe,
    PageState,
    StudyTimeCard,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './dashboard.html',
  styleUrl: './student.css',
})
export class DashboardPage {
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(ProgressApi);
  protected readonly state = createLoader(() => this.api.dashboard());
  protected readonly d = computed(() => this.state.data());

  protected readonly greeting = computed<MessageKey>(() => {
    const h = new Date().getHours();
    return h < 12
      ? 'dash.greeting.morning'
      : h < 18
        ? 'dash.greeting.day'
        : 'dash.greeting.evening';
  });

  protected readonly eyebrow = computed(() => {
    const reason = this.d()?.nextLesson?.reason;
    return this.i18n.t(
      reason === 'IN_PROGRESS'
        ? 'dash.next.resume'
        : reason === 'NEXT_IN_PATH'
          ? 'dash.next.next'
          : 'dash.next.start',
    );
  });

  /** Concrete steps for today with a time estimate (about 10 seconds per flash card). */
  protected readonly plan = computed(() => {
    const d = this.d();
    if (!d) return null;
    const steps: { icon: IconName; label: string; minutes: number; route: string[]; query?: Record<string, number> }[] = [];
    if (d.vocabulary.due > 0) {
      const n = Math.min(20, d.vocabulary.due);
      steps.push({ icon: 'layers', label: this.i18n.t('plan.words', { n }), minutes: Math.ceil(n / 6), route: ['/app/revision'] });
    }
    if (d.nextLesson) {
      steps.push({ icon: 'book-open', label: d.nextLesson.title, minutes: d.nextLesson.estimatedMinutes, route: ['/app/lessons', d.nextLesson.id] });
    }
    steps.push({ icon: 'mic', label: this.i18n.t('plan.talk'), minutes: 5, route: ['/app/tutor'], query: { voice: 1 } });
    steps.push({ icon: 'library', label: this.i18n.t('plan.source'), minutes: 5, route: ['/app/library'] });
    return { steps, total: steps.reduce((sum, s) => sum + s.minutes, 0) };
  });

  protected readonly pathFinished = computed(() => {
    const d = this.d();
    return !!d && !d.nextLesson && d.overall.total > 0 && d.overall.completed === d.overall.total;
  });

  protected activity(a: ActivityItem): { icon: IconName; label: string } {
    const meta = ACTIVITY[a.type] ?? { icon: 'info', key: 'activity.LESSON_STARTED' };
    return { icon: meta.icon, label: this.i18n.t(meta.key) };
  }
}
