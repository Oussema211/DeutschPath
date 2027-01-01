import { DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ProgressApi } from '../../core/api/apis';
import { I18nService } from '../../core/i18n/i18n.service';
import { LevelBadge } from '../../design-system/badge/badge';
import { Icon } from '../../design-system/icon/icon';
import { ProgressBar, ProgressRing } from '../../design-system/progress/progress';
import { RelativeTimePipe, ShortDatePipe } from '../../shared/formatting';
import { createLoader } from '../../shared/loader';
import { PageState } from '../../shared/page-state';
import { StudyTimeCard } from './study-time-card';

const WEEKS = 12;

@Component({
  selector: 'dp-progress-page',
  imports: [
    DecimalPipe,
    RouterLink,
    LevelBadge,
    Icon,
    ProgressBar,
    ProgressRing,
    RelativeTimePipe,
    ShortDatePipe,
    PageState,
    StudyTimeCard,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './progress.html',
  styleUrls: ['./student.css', './progress.css'],
})
export class ProgressPage {
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(ProgressApi);
  protected readonly state = createLoader(() => this.api.progress());

  /** 12-week activity grid (Mon→Sun columns), from the server's list of active days. */
  protected readonly calendar = computed(() => {
    const days = new Set(this.state.data()?.activeDays ?? []);
    const now = new Date();
    const today = new Date(now.getFullYear(), now.getMonth(), now.getDate());
    const mondayOffset = (today.getDay() + 6) % 7; // 0 = Monday
    const cursor = new Date(today);
    cursor.setDate(today.getDate() - mondayOffset - (WEEKS - 1) * 7);
    const weeks: { date: string; active: boolean; future: boolean }[][] = [];
    for (let w = 0; w < WEEKS; w++) {
      const col: { date: string; active: boolean; future: boolean }[] = [];
      for (let d = 0; d < 7; d++) {
        const iso = `${cursor.getFullYear()}-${String(cursor.getMonth() + 1).padStart(2, '0')}-${String(cursor.getDate()).padStart(2, '0')}`;
        col.push({ date: iso, active: days.has(iso), future: cursor > today });
        cursor.setDate(cursor.getDate() + 1);
      }
      weeks.push(col);
    }
    return weeks;
  });

  protected readonly activeCount = computed(
    () =>
      this.calendar()
        .flat()
        .filter((d) => d.active).length,
  );

  protected skillLabel(skill: string): string {
    return this.i18n.t(`skill.${skill}` as 'skill.GRAMMAR');
  }
}
