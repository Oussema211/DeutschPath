import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import type { Feedback } from '../../../core/api/models';
import { I18nService } from '../../../core/i18n/i18n.service';
import { Icon } from '../../../design-system/icon/icon';
import type { IconName } from '../../../design-system/icon/icon.registry';

/** Server feedback: verdict, the correct answer, explanation and the related objective. */
@Component({
  selector: 'dp-exercise-feedback',
  imports: [Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '[class]': "'fb fb--' + feedback().result.toLowerCase()", role: 'status' },
  template: `
    <div class="fb__head">
      <dp-icon [name]="icon()" [size]="22" />
      <strong>{{ title() }}</strong>
    </div>
    @if (feedback().result !== 'CORRECT' && feedback().correctAnswer) {
      <p class="fb__line">
        <span class="fb__label">{{
          feedback().result === 'PENDING_REVIEW' ? i18n.t('fb.sample') : i18n.t('fb.correctAnswer')
        }}</span>
        <span class="dp-de" lang="de">{{ feedback().correctAnswer }}</span>
      </p>
    }
    @if (feedback().evaluatorFeedback) {
      <p class="fb__line">{{ feedback().evaluatorFeedback }}</p>
    }
    @if (feedback().explanation) {
      <p class="fb__line fb__explanation" dir="auto">{{ feedback().explanation }}</p>
    }
    @if (feedback().objective) {
      <p class="fb__objective">
        <dp-icon name="target" [size]="14" /> {{ feedback().objective!.description }}
      </p>
    }
  `,
  styles: `
    :host {
      display: grid;
      gap: 8px;
      padding: 16px;
      border-radius: var(--radius-md);
      border: 1.5px solid var(--fb);
      background: color-mix(in srgb, var(--fb) 9%, var(--surface));
      animation: dp-fade-up var(--dur-slow) var(--ease-out);
    }
    :host(.fb--correct) {
      --fb: var(--olive);
    }
    :host(.fb--incorrect) {
      --fb: var(--terracotta);
    }
    :host(.fb--partial) {
      --fb: var(--state-progress);
    }
    :host(.fb--pending_review) {
      --fb: var(--primary);
    }
    .fb__head {
      display: flex;
      align-items: center;
      gap: 10px;
      color: var(--fb);
    }
    .fb__head strong {
      font-size: 1.0625rem;
    }
    .fb__line {
      margin: 0;
    }
    .fb__label {
      font-weight: 700;
      margin-inline-end: 6px;
    }
    .fb__explanation {
      color: var(--ink-soft);
    }
    .fb__objective {
      display: flex;
      align-items: center;
      gap: 6px;
      margin: 0;
      font-size: var(--text-small);
      color: var(--muted);
    }
  `,
})
export class ExerciseFeedback {
  readonly feedback = input.required<Feedback>();
  protected readonly i18n = inject(I18nService);

  protected readonly icon = computed<IconName>(() => {
    switch (this.feedback().result) {
      case 'CORRECT':
        return 'circle-check';
      case 'PARTIAL':
        return 'circle-alert';
      case 'PENDING_REVIEW':
        return 'clock';
      default:
        return 'x';
    }
  });

  protected readonly title = computed(() => this.i18n.t(`fb.${this.feedback().result}` as const));
}
