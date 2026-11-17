import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { I18nService } from '../../core/i18n/i18n.service';
import { Icon } from '../icon/icon';
import type { IconName } from '../icon/icon.registry';

export type LessonState = 'locked' | 'available' | 'in_progress' | 'completed' | 'mastered';

const ICON_BY_STATE: Record<LessonState, IconName> = {
  locked: 'lock',
  available: 'play',
  in_progress: 'clock',
  completed: 'check',
  mastered: 'star',
};

/**
 * Lesson state indicator: the one visual language for lesson status across the app.
 * Shape + icon + (optional) text label — color is never the only signal.
 */
@Component({
  selector: 'dp-lesson-state',
  imports: [Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    '[class]': "'dp-ls dp-ls--' + state()",
    role: 'img',
    '[attr.aria-label]': 'text()',
    '[style.--ls-size.px]': 'size()',
  },
  template: `
    <span class="dp-ls__dot">
      <dp-icon [name]="icon()" [size]="size() * 0.5" [strokeWidth]="2.25" />
    </span>
    @if (showLabel()) {
      <span class="dp-ls__label" aria-hidden="true">{{ text() }}</span>
    }
  `,
  styles: `
    :host {
      display: inline-flex;
      align-items: center;
      gap: 8px;
      --s: var(--state-available);
      --s-soft: var(--state-available-soft);
    }
    .dp-ls__dot {
      display: inline-grid;
      place-items: center;
      width: var(--ls-size);
      height: var(--ls-size);
      border-radius: 50%;
      color: var(--s);
      background: var(--s-soft);
      border: 2px solid var(--s);
      box-sizing: border-box;
    }
    .dp-ls__label {
      font-size: var(--text-small);
      font-weight: 600;
      color: var(--s);
    }
    :host(.dp-ls--locked) {
      --s: var(--state-locked);
      --s-soft: var(--state-locked-soft);
    }
    :host(.dp-ls--locked) .dp-ls__dot {
      border-style: dashed;
    }
    :host(.dp-ls--in_progress) {
      --s: var(--state-progress);
      --s-soft: var(--state-progress-soft);
    }
    :host(.dp-ls--completed) {
      --s: var(--state-completed);
      --s-soft: var(--state-completed-soft);
    }
    :host(.dp-ls--completed) .dp-ls__dot,
    :host(.dp-ls--mastered) .dp-ls__dot {
      color: #fff;
      background: var(--s);
    }
    :host(.dp-ls--mastered) {
      --s: var(--state-completed);
      --s-soft: var(--state-completed-soft);
    }
    :host(.dp-ls--mastered) .dp-ls__dot {
      box-shadow: 0 0 0 3px var(--accent);
    }
  `,
})
export class LessonStateIndicator {
  readonly state = input.required<LessonState>();
  readonly size = input<number>(28);
  readonly showLabel = input<boolean>(false);

  private readonly i18n = inject(I18nService);
  protected readonly icon = computed(() => ICON_BY_STATE[this.state()]);
  protected readonly text = computed(() => this.i18n.t(`lesson.state.${this.state()}` as const));
}
