import { ChangeDetectionStrategy, Component, computed, inject, input, output } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { I18nService } from '../../core/i18n/i18n.service';
import { Icon } from '../icon/icon';

export interface StepItem {
  id: string;
  label: string;
  /** Completed steps show a check. */
  done?: boolean;
  /** Locked steps cannot be selected. */
  locked?: boolean;
}

/**
 * Horizontal step indicator (lesson steps, onboarding). Steps are buttons only when
 * `navigable` is true and the step isn't locked; otherwise they are plain indicators.
 */
@Component({
  selector: 'dp-stepper',
  imports: [Icon, NgTemplateOutlet],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <p class="dp-sr-only" aria-live="polite">{{ status() }}</p>
    <ol class="dp-stepper">
      @for (step of steps(); track step.id; let i = $index) {
        <li
          class="dp-step"
          [class.dp-step--active]="i === activeIndex()"
          [class.dp-step--done]="step.done"
          [class.dp-step--locked]="step.locked"
        >
          @if (navigable() && !step.locked) {
            <button
              type="button"
              class="dp-step__btn"
              [attr.aria-current]="i === activeIndex() ? 'step' : null"
              (click)="stepSelect.emit(step.id)"
            >
              <ng-container *ngTemplateOutlet="inner; context: { $implicit: step, i }" />
            </button>
          } @else {
            <span class="dp-step__btn" [attr.aria-current]="i === activeIndex() ? 'step' : null">
              <ng-container *ngTemplateOutlet="inner; context: { $implicit: step, i }" />
            </span>
          }
        </li>
      }
    </ol>
    <ng-template #inner let-step let-i="i">
      <span class="dp-step__marker">
        @if (step.done) {
          <dp-icon name="check" [size]="14" [strokeWidth]="2.5" />
        } @else if (step.locked) {
          <dp-icon name="lock" [size]="12" />
        } @else {
          {{ i + 1 }}
        }
      </span>
      <span class="dp-step__label">{{ step.label }}</span>
    </ng-template>
  `,
  styles: `
    .dp-stepper {
      display: flex;
      gap: 4px;
      margin: 0;
      padding: 0;
      list-style: none;
      overflow-x: auto;
      scrollbar-width: none;
    }
    .dp-step {
      flex: 1 1 0;
      min-width: max-content;
      position: relative;
    }
    .dp-step::after {
      content: '';
      position: absolute;
      inset-inline: 0;
      bottom: 0;
      height: 3px;
      border-radius: 2px;
      background: var(--surface-3);
      transition: background-color var(--dur-slow) var(--ease-out);
    }
    .dp-step--done::after {
      background: var(--olive);
    }
    .dp-step--active::after {
      background: var(--primary);
    }
    .dp-step__btn {
      display: flex;
      align-items: center;
      gap: 8px;
      width: 100%;
      padding: 8px 4px 12px;
      border: none;
      background: none;
      font: inherit;
      color: var(--muted);
      text-align: start;
    }
    button.dp-step__btn {
      cursor: pointer;
      border-radius: var(--radius-sm);
    }
    button.dp-step__btn:hover {
      color: var(--ink);
    }
    .dp-step--active .dp-step__btn {
      color: var(--ink);
    }
    .dp-step__marker {
      display: inline-grid;
      place-items: center;
      width: 24px;
      height: 24px;
      flex-shrink: 0;
      border-radius: 50%;
      font-size: var(--text-caption);
      font-weight: 700;
      background: var(--surface-2);
      color: var(--muted);
      transition:
        background-color var(--dur-base) var(--ease-out),
        color var(--dur-base);
    }
    .dp-step--active .dp-step__marker {
      background: var(--primary);
      color: var(--primary-ink);
    }
    .dp-step--done .dp-step__marker {
      background: var(--olive);
      color: #fff;
    }
    .dp-step__label {
      font-size: var(--text-small);
      font-weight: 600;
      white-space: nowrap;
    }
    @media (max-width: 40rem) {
      .dp-step:not(.dp-step--active) .dp-step__label {
        display: none;
      }
    }
  `,
})
export class Stepper {
  readonly steps = input.required<readonly StepItem[]>();
  readonly activeIndex = input<number>(0);
  readonly navigable = input<boolean>(false);
  readonly stepSelect = output<string>();

  private readonly i18n = inject(I18nService);
  protected readonly status = computed(() => {
    const step = this.steps()[this.activeIndex()];
    const position = this.i18n.t('stepper.step', {
      current: this.activeIndex() + 1,
      total: this.steps().length,
    });
    return step ? `${position} — ${step.label}` : position;
  });
}
