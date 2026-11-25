import { ChangeDetectionStrategy, Component, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { I18nService } from '../../core/i18n/i18n.service';
import { LevelBadge, type CefrLevel } from '../badge/badge';
import { Button } from '../button/button';
import { Icon } from '../icon/icon';
import { ProgressBar } from '../progress/progress';

@Component({
  selector: 'dp-next-up-card',
  imports: [RouterLink, LevelBadge, Button, Icon, ProgressBar],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <article class="nu" [attr.aria-labelledby]="'nu-title'">
      <img
        class="nu__photo"
        src="images/berlin-night-sm.webp"
        alt=""
        aria-hidden="true"
        loading="lazy"
        decoding="async"
      />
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
      background: radial-gradient(ellipse at 20% 110%, #1a3080 0%, #0d1848 55%, #080d2e 100%);
      color: #f4f1ea;
      box-shadow: var(--shadow-3), var(--shadow-glow);
      isolation: isolate;
      transition: transform var(--dur-base) var(--ease-luxury), box-shadow var(--dur-base) var(--ease-luxury);
    }
    .nu:hover {
      transform: translateY(-3px);
      box-shadow: var(--shadow-3), 0 0 60px -12px color-mix(in srgb, var(--primary) 36%, transparent);
    }
    :host-context([data-theme='dark']) .nu {
      background: radial-gradient(ellipse at 20% 110%, #1e2e70 0%, #121b4a 55%, #0a0f28 100%);
    }
    /* Photographic depth: Berlin skyline fading into the card. */
    .nu__photo {
      position: absolute;
      inset-block: 0;
      inset-inline-end: 0;
      z-index: -2;
      width: 64%;
      height: 100%;
      max-width: none;
      object-fit: cover;
      opacity: 0.5;
      mask-image: linear-gradient(to left, #000 25%, transparent 95%);
      -webkit-mask-image: linear-gradient(to left, #000 25%, transparent 95%);
      transition: transform 1.6s var(--ease-luxury), opacity var(--dur-slow) var(--ease-out);
    }
    :host-context([dir='rtl']) .nu__photo {
      mask-image: linear-gradient(to right, #000 25%, transparent 95%);
      -webkit-mask-image: linear-gradient(to right, #000 25%, transparent 95%);
    }
    .nu:hover .nu__photo {
      transform: scale(1.06);
      opacity: 0.62;
    }
    @media (max-width: 47.99rem) {
      .nu__photo {
        width: 100%;
        opacity: 0.28;
      }
    }
    /* Rich layered geometric pattern + gold radial glow */
    .nu__pattern {
      position: absolute;
      inset: 0;
      z-index: -1;
      background:
        radial-gradient(circle at 90% -10%, rgb(242 169 59 / 0.35), transparent 44%),
        radial-gradient(circle at 10% 100%, rgb(102 56 192 / 0.2), transparent 42%),
        repeating-conic-gradient(
            from 45deg at 50% 50%,
            rgb(255 255 255 / 0.028) 0 25%,
            transparent 0 50%
          )
          0 0 / 24px 24px;
      mask-image: linear-gradient(to left, #000 15%, transparent 80%);
    }
    :host-context([dir='rtl']) .nu__pattern {
      mask-image: linear-gradient(to right, #000 15%, transparent 80%);
    }
    .nu__body {
      display: grid;
      gap: 14px;
      justify-items: start;
      padding: clamp(28px, 4vw, 48px);
    }
    .nu__meta {
      display: flex;
      align-items: center;
      gap: 10px;
    }
    .nu__eyebrow {
      font-size: var(--text-caption);
      font-weight: 800;
      letter-spacing: 0.16em;
      text-transform: uppercase;
      color: #ffc163;
    }
    .nu__title {
      margin: 0;
      font-family: var(--font-display);
      font-size: clamp(1.875rem, 1.3rem + 2vw, 2.875rem);
      font-weight: 600;
      line-height: 1.08;
      letter-spacing: -0.025em;
      max-width: 22ch;
      text-wrap: balance;
    }
    .nu__objective {
      margin: 0;
      max-width: 54ch;
      color: rgb(244 241 234 / 0.78);
      line-height: 1.6;
    }
    .nu__facts {
      display: flex;
      flex-wrap: wrap;
      gap: 8px 22px;
      font-size: var(--text-small);
      color: rgb(244 241 234 / 0.72);
    }
    .nu__facts span {
      display: inline-flex;
      align-items: center;
      gap: 6px;
    }
    .nu__progress {
      width: min(340px, 100%);
      --surface-3: rgb(255 255 255 / 0.14);
    }
    .nu__cta {
      margin-top: 10px;
      box-shadow: 0 4px 20px -6px color-mix(in srgb, var(--accent) 60%, transparent);
    }
  `,
})
export class NextUpCard {
  readonly eyebrow = input.required<string>();
  readonly title = input.required<string>();
  readonly objective = input<string>('');
  readonly level = input<CefrLevel | null>(null);
  readonly durationMin = input<number | null>(null);
  readonly reason = input<string>('');
  readonly progress = input<number | null>(null);
  readonly actionLabel = input.required<string>();
  readonly route = input.required<string | readonly unknown[]>();

  protected readonly i18n = inject(I18nService);
}
