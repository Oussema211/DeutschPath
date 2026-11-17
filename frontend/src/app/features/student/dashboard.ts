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

  protected readonly pathFinished = computed(() => {
    const d = this.d();
    return !!d && !d.nextLesson && d.overall.total > 0 && d.overall.completed === d.overall.total;
  });

  protected activity(a: ActivityItem): { icon: IconName; label: string } {
    const meta = ACTIVITY[a.type] ?? { icon: 'info', key: 'activity.LESSON_STARTED' };
    return { icon: meta.icon, label: this.i18n.t(meta.key) };
  }
}
