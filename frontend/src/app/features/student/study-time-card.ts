import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { I18nService } from '../../core/i18n/i18n.service';
import { StudyTimer } from '../../core/study/study-timer';
import { Icon } from '../../design-system/icon/icon';
import { ProgressRing } from '../../design-system/progress/progress';

export function formatDuration(i18n: I18nService, seconds: number): string {
  const min = Math.floor(seconds / 60);
  return min < 60
    ? i18n.t('time.min', { m: min })
    : i18n.t('time.hmin', { h: Math.floor(min / 60), m: min % 60 });
}

/** Today's measured study time against the daily goal; `detailed` adds the totals and explanation. */
@Component({
  selector: 'dp-study-time-card',
  imports: [Icon, ProgressRing, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './student.css',
  styles: `
    :host { display: contents; }
    .tm-today { display: grid; gap: 4px; }
    .tm-week { display: grid; gap: 10px; }
    .tm-week h3 { margin: 0; font-size: var(--text-small); font-weight: 600; color: var(--muted); }
    .tm-plot { position: relative; display: grid; grid-template-columns: repeat(7, 1fr); height: 88px;
      margin: 0; padding: 0; list-style: none; border-bottom: 1px solid var(--line-strong); }
    .tm-day { position: relative; display: flex; align-items: flex-end; justify-content: center; }
    .tm-bar { width: min(22px, 60%); min-height: 0; border-radius: 4px 4px 0 0; background: var(--primary); opacity: 0.55; }
    .tm-day.is-today .tm-bar { opacity: 1; }
    .tm-tip { position: absolute; z-index: 2; bottom: 100%; inset-inline-start: 50%; translate: -50% 0; padding: 4px 8px;
      border-radius: 8px; background: var(--ink); color: var(--paper); font-size: 0.75rem; white-space: nowrap;
      opacity: 0; pointer-events: none; }
    :host-context([dir='rtl']) .tm-tip { translate: 50% 0; }
    .tm-day:hover .tm-tip { opacity: 1; }
    .tm-goal { position: absolute; inset-inline: 0; border-top: 1px dashed var(--muted); pointer-events: none; }
    .tm-names { display: grid; grid-template-columns: repeat(7, 1fr); text-align: center; font-size: 0.75rem; color: var(--muted); }
    .tm-names .is-today { color: var(--ink); font-weight: 700; }
    .tm-totals { display: flex; flex-wrap: wrap; gap: 8px 24px; font-size: var(--text-small); }
    .tm-link { display: inline-flex; align-items: center; min-height: 32px; justify-self: start; color: var(--primary); font-size: var(--text-small); font-weight: 650; }
  `,
  template: `
    @if (timer.time(); as t) {
      <section class="dp-card st-card st-tone-indigo" aria-labelledby="study-time">
        <h2 id="study-time" class="st-card__title"><dp-icon name="timer" [size]="18" />{{ i18n.t('time.title') }}</h2>
        <div class="st-progress">
          @if (t.goalMinutes) {
            <dp-progress-ring [value]="ring()" [size]="88" [tone]="left() ? 'primary' : 'success'" [label]="i18n.t('time.today')">
              @if (left()) {
                <strong class="dp-num text-lg">{{ ring() }}%</strong>
              } @else {
                <dp-icon name="check" [size]="28" />
              }
            </dp-progress-ring>
          }
          <div class="tm-today">
            <strong class="dp-num text-lg">{{ duration(t.todaySeconds) }}</strong>
            @if (t.goalMinutes) {
              <span class="dp-muted text-sm">{{ i18n.t('time.goal', { n: t.goalMinutes }) }}</span>
              <span class="text-sm">{{ left() ? i18n.t('time.left', { n: left() }) : i18n.t('time.goalReached') }}</span>
            } @else {
              <span class="dp-muted text-sm">{{ i18n.t('time.today') }}</span>
            }
          </div>
        </div>
        <div class="tm-week">
          <h3>{{ i18n.t('time.week') }} · {{ duration(t.weekSeconds) }}</h3>
          <ol class="tm-plot">
            @for (d of days(); track d.date) {
              <li class="tm-day" [class.is-today]="$last">
                <span class="dp-sr-only">{{ d.long }}: {{ d.label }}</span>
                <span class="tm-bar" [style.height.%]="d.height"></span>
                <span class="tm-tip" aria-hidden="true">{{ d.label }}</span>
              </li>
            }
            @if (t.goalMinutes) {
              <li class="tm-goal" aria-hidden="true" [style.bottom.%]="goalHeight()"></li>
            }
          </ol>
          <div class="tm-names" aria-hidden="true">
            @for (d of days(); track d.date) {
              <span [class.is-today]="$last">{{ d.short }}</span>
            }
          </div>
        </div>
        @if (detailed()) {
          <div class="tm-totals">
            <span>{{ i18n.t('time.total') }}: <strong>{{ duration(t.totalSeconds) }}</strong></span>
          </div>
          <p class="dp-muted m-0 text-sm">{{ i18n.t('time.hint') }}</p>
        }
        <a class="tm-link" routerLink="/app/profile">{{ i18n.t(t.goalMinutes ? 'time.editGoal' : 'time.noGoal') }}</a>
      </section>
    }
  `,
})
export class StudyTimeCard {
  protected readonly i18n = inject(I18nService);
  protected readonly timer = inject(StudyTimer);
  readonly detailed = input(false);

  constructor() {
    // The goal may have just been changed on the profile page.
    this.timer.reload();
  }

  protected duration(seconds: number): string {
    return formatDuration(this.i18n, seconds);
  }

  /** Minutes still to do; 0 once the goal is reached. */
  protected readonly left = computed(() => {
    const t = this.timer.time();
    return t ? Math.max(0, Math.ceil((t.goalMinutes * 60 - t.todaySeconds) / 60)) : 0;
  });
  protected readonly ring = computed(() => {
    const t = this.timer.time();
    return t?.goalMinutes ? Math.min(100, Math.floor((t.todaySeconds / (t.goalMinutes * 60)) * 100)) : 0;
  });
  /** Top of the plot, with headroom above the goal line. */
  private readonly scale = computed(() => {
    const t = this.timer.time();
    return Math.max(60, (t?.goalMinutes ?? 0) * 60 * 1.15, ...(t?.week ?? []).map((d) => d.seconds));
  });
  protected readonly goalHeight = computed(() => (((this.timer.time()?.goalMinutes ?? 0) * 60) / this.scale()) * 100);
  protected readonly days = computed(() => {
    const locale = this.i18n.locale();
    return (this.timer.time()?.week ?? []).map((d) => {
      const date = new Date(`${d.date}T12:00:00`);
      return {
        date: d.date,
        label: this.duration(d.seconds),
        height: (d.seconds / this.scale()) * 100,
        short: new Intl.DateTimeFormat(locale, { weekday: locale === 'ar' ? 'narrow' : 'short' }).format(date),
        long: new Intl.DateTimeFormat(locale, { weekday: 'long' }).format(date),
      };
    });
  });
}
