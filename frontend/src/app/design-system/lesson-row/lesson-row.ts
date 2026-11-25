import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { RouterLink } from '@angular/router';
import { I18nService } from '../../core/i18n/i18n.service';
import { Icon } from '../icon/icon';
import { LessonStateIndicator, type LessonState } from '../lesson-state/lesson-state';

/**
 * One lesson in a unit list. Locked lessons render as non-interactive rows (no dead links);
 * the next recommended lesson gets the `current` emphasis.
 */
@Component({
  selector: 'dp-lesson-row',
  imports: [NgTemplateOutlet, RouterLink, Icon, LessonStateIndicator],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ng-template #content>
      <dp-lesson-state [state]="state()" [size]="36" />
      <span class="lr__text">
        <span class="lr__title" dir="auto">{{ title() }}</span>
        <span class="lr__sub">
          <span class="lr__state">{{ stateText() }}</span>
          <span aria-hidden="true">·</span>
          <span>{{ i18n.t('common.minutes', { n: durationMin() }) }}</span>
          @if (subtitle()) {
            <span aria-hidden="true">·</span>
            <span>{{ subtitle() }}</span>
          }
        </span>
      </span>
      @if (!locked()) {
        <dp-icon name="chevron-right" [size]="20" class="lr__chev" />
      }
    </ng-template>

    @if (locked()) {
      <div class="lr lr--locked" [attr.aria-disabled]="true">
        <ng-container *ngTemplateOutlet="content" />
      </div>
    } @else {
      <a
        class="lr"
        [class.lr--current]="current()"
        [routerLink]="route()"
        [attr.aria-current]="current() ? 'step' : null"
      >
        <ng-container *ngTemplateOutlet="content" />
      </a>
    }
  `,
  styles: `
    .lr {
      display: flex;
      align-items: center;
      gap: 16px;
      padding: 14px 18px;
      border-radius: var(--radius-md);
      color: inherit;
      text-decoration: none;
      border: 1.5px solid transparent;
      background: var(--surface);
      box-shadow: var(--shadow-1);
      transition:
        background-color var(--dur-fast) var(--ease-luxury),
        border-color var(--dur-fast) var(--ease-luxury),
        box-shadow var(--dur-fast) var(--ease-luxury),
        transform var(--dur-fast) var(--ease-spring);
    }
    a.lr:hover {
      background: var(--surface);
      border-color: var(--line-strong);
      transform: translateX(4px);
      box-shadow: var(--shadow-2);
    }
    a.lr:active {
      transform: translateX(2px);
    }
    .lr--current {
      background: linear-gradient(135deg, var(--primary-soft), color-mix(in srgb, var(--primary-soft) 40%, var(--surface)));
      border-color: color-mix(in srgb, var(--primary) 40%, transparent);
      box-shadow: 0 2px 12px -2px color-mix(in srgb, var(--primary) 20%, transparent);
    }
    a.lr--current:hover {
      border-color: var(--primary);
      box-shadow: 0 4px 18px -2px color-mix(in srgb, var(--primary) 30%, transparent);
    }
    .lr--locked {
      opacity: 0.6;
      cursor: not-allowed;
      background: var(--surface-2);
      box-shadow: none;
    }
    .lr__text {
      display: grid;
      gap: 3px;
      flex: 1;
      min-width: 0;
    }
    .lr__title {
      font-weight: 650;
      line-height: 1.3;
      letter-spacing: -0.01em;
    }
    .lr__sub {
      display: flex;
      flex-wrap: wrap;
      gap: 6px;
      font-size: var(--text-small);
      color: var(--muted);
    }
    .lr__chev {
      color: var(--muted);
      transition: transform var(--dur-fast) var(--ease-spring), color var(--dur-fast);
    }
    a.lr:hover .lr__chev {
      color: var(--primary);
      transform: translateX(3px);
    }
  `,
})
export class LessonRow {
  readonly title = input.required<string>();
  readonly state = input.required<LessonState>();
  readonly durationMin = input.required<number>();
  readonly subtitle = input<string>('');
  readonly route = input<string | readonly unknown[] | null>(null);
  readonly current = input<boolean>(false);

  protected readonly i18n = inject(I18nService);
  protected readonly locked = computed(() => this.state() === 'locked' || this.route() === null);
  protected readonly stateText = computed(() =>
    this.i18n.t(`lesson.state.${this.state()}` as const),
  );
}
