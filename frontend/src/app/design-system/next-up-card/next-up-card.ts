import { ChangeDetectionStrategy, Component, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { I18nService } from '../../core/i18n/i18n.service';
import { LevelBadge, type CefrLevel } from '../badge/badge';
import { Button } from '../button/button';
import { Icon } from '../icon/icon';
import { ProgressBar } from '../progress/progress';

/**
 * The single most important element of the student app: the next recommended activity.
 * Exactly one per screen. Data comes from the server's Next-Best-Activity engine.
 */
@Component({
  selector: 'dp-next-up-card',
  imports: [RouterLink, LevelBadge, Button, Icon, ProgressBar],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <article class="nu" [attr.aria-labelledby]="'nu-title'">
      <div class="nu__pattern" aria-hidden="true"></div>
      <div class="nu__body">
        <div class="nu__meta">
          <span class="nu__eyebrow">{{ eyebrow() }}</span>
          @if (level()) {
            <dp-level-badge [level]="level()!" size="sm" />
          }
        </div>
        <h2 id="nu-title" class="nu__title" dir="auto">{{ title() }}</h2>
        @if (objective()) {
          <p class="nu__objective" dir="auto">{{ objective() }}</p>
        }
        <div class="nu__facts">
          @if (durationMin()) {
            <span
              ><dp-icon name="clock" [size]="16" />
              {{ i18n.t('common.minutes', { n: durationMin()! }) }}</span
            >
          }
          @if (reason()) {
            <span><dp-icon name="sparkles" [size]="16" /> {{ reason() }}</span>
          }
        </div>
        @if (progress() !== null) {
          <dp-progress-bar
            class="nu__progress"
            [value]="progress()!"
            tone="accent"
            [height]="6"
            [label]="i18n.t('progress.label')"
          />
        }
        <a
          dpButton
          variant="accent"
          size="lg"
          trailingIcon="arrow-right"
          [routerLink]="route()"
          class="nu__cta"
        >
          {{ actionLabel() }}
        </a>
      </div>
    </article>
  `,
  styles: `
    .nu {
      position: relative;
      overflow: hidden;
      border-radius: var(--radius-xl);
      background: #14205a;
      color: #f4f1ea;
      box-shadow: var(--shadow-3);
      isolation: isolate;
    }
    :host-context([data-theme='dark']) .nu {
      background: #1a2766;
    }
    /* Quiet zellige-inspired geometry instead of a loud gradient */
    .nu__pattern {
      position: absolute;
      inset: 0;
      z-index: -1;
      background:
        radial-gradient(circle at 100% 0%, rgb(242 169 59 / 0.28), transparent 42%),
        repeating-conic-gradient(
            from 45deg at 50% 50%,
            rgb(255 255 255 / 0.035) 0 25%,
            transparent 0 50%
          )
          0 0 / 28px 28px;
      mask-image: linear-gradient(to left, #000 10%, transparent 75%);
    }
    :host-context([dir='rtl']) .nu__pattern {
      mask-image: linear-gradient(to right, #000 10%, transparent 75%);
      background:
        radial-gradient(circle at 0% 0%, rgb(242 169 59 / 0.28), transparent 42%),
        repeating-conic-gradient(
            from 45deg at 50% 50%,
            rgb(255 255 255 / 0.035) 0 25%,
            transparent 0 50%
          )
          0 0 / 28px 28px;
    }
    .nu__body {
      display: grid;
      gap: 12px;
      justify-items: start;
      padding: clamp(24px, 4vw, 40px);
    }
    .nu__meta {
      display: flex;
      align-items: center;
      gap: 10px;
    }
    .nu__eyebrow {
      font-size: var(--text-caption);
      font-weight: 700;
      letter-spacing: 0.14em;
      text-transform: uppercase;
      color: #ffc163;
    }
    .nu__title {
      margin: 0;
      font-family: var(--font-display);
      font-size: clamp(1.75rem, 1.3rem + 1.8vw, 2.625rem);
      font-weight: 600;
      line-height: 1.1;
      letter-spacing: -0.02em;
      max-width: 22ch;
      text-wrap: balance;
    }
    .nu__objective {
      margin: 0;
      max-width: 52ch;
      color: rgb(244 241 234 / 0.82);
    }
    .nu__facts {
      display: flex;
      flex-wrap: wrap;
      gap: 8px 20px;
      font-size: var(--text-small);
      color: rgb(244 241 234 / 0.78);
    }
    .nu__facts span {
      display: inline-flex;
      align-items: center;
      gap: 6px;
    }
    .nu__progress {
      width: min(320px, 100%);
      --surface-3: rgb(255 255 255 / 0.16);
    }
    .nu__cta {
      margin-top: 8px;
    }
  `,
})
export class NextUpCard {
  readonly eyebrow = input.required<string>();
  readonly title = input.required<string>();
  readonly objective = input<string>('');
  readonly level = input<CefrLevel | null>(null);
  readonly durationMin = input<number | null>(null);
  /** Why this is recommended — shown to build trust in the recommendation. */
  readonly reason = input<string>('');
  /** 0–100 when resuming an activity; null when starting fresh. */
  readonly progress = input<number | null>(null);
  readonly actionLabel = input.required<string>();
  readonly route = input.required<string | readonly unknown[]>();

  protected readonly i18n = inject(I18nService);
}
