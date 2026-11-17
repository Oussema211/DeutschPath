import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

function clampPercent(value: number, max: number): number {
  if (!Number.isFinite(value) || !Number.isFinite(max) || max <= 0) return 0;
  return Math.min(100, Math.max(0, (value / max) * 100));
}

export type ProgressTone = 'primary' | 'accent' | 'success';

/**
 * Circular progress. Animates via stroke-dashoffset (GPU-friendly, honours reduced motion
 * through the --dur-progress token). Center content is projected.
 */
@Component({
  selector: 'dp-progress-ring',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    role: 'progressbar',
    'aria-valuemin': '0',
    '[attr.aria-valuemax]': 'max()',
    '[attr.aria-valuenow]': 'value()',
    '[attr.aria-label]': 'label() || null',
    '[style.width.px]': 'size()',
    '[style.height.px]': 'size()',
    '[class]': "'dp-ring dp-ring--' + tone()",
  },
  template: `
    <svg [attr.viewBox]="'0 0 ' + size() + ' ' + size()" aria-hidden="true">
      <circle
        class="dp-ring__track"
        [attr.cx]="center()"
        [attr.cy]="center()"
        [attr.r]="radius()"
        [attr.stroke-width]="stroke()"
      />
      <circle
        class="dp-ring__bar"
        [attr.cx]="center()"
        [attr.cy]="center()"
        [attr.r]="radius()"
        [attr.stroke-width]="stroke()"
        [attr.stroke-dasharray]="circumference()"
        [style.stroke-dashoffset]="offset()"
      />
    </svg>
    <div class="dp-ring__center"><ng-content /></div>
  `,
  styles: `
    :host {
      position: relative;
      display: inline-grid;
      place-items: center;
      flex-shrink: 0;
    }
    svg {
      position: absolute;
      inset: 0;
      transform: rotate(-90deg);
    }
    :host-context([dir='rtl']) svg {
      transform: rotate(-90deg) scaleY(-1);
    }
    circle {
      fill: none;
    }
    .dp-ring__track {
      stroke: var(--surface-3);
    }
    .dp-ring__bar {
      stroke: var(--ring);
      stroke-linecap: round;
      transition: stroke-dashoffset var(--dur-progress) var(--ease-out);
    }
    :host(.dp-ring--primary) {
      --ring: var(--primary);
    }
    :host(.dp-ring--accent) {
      --ring: var(--accent);
    }
    :host(.dp-ring--success) {
      --ring: var(--olive);
    }
    .dp-ring__center {
      position: relative;
      text-align: center;
      line-height: 1.1;
    }
  `,
})
export class ProgressRing {
  readonly value = input<number>(0);
  readonly max = input<number>(100);
  readonly size = input<number>(72);
  readonly stroke = input<number>(7);
  readonly tone = input<ProgressTone>('primary');
  readonly label = input<string>('');

  protected readonly center = computed(() => this.size() / 2);
  protected readonly radius = computed(() => (this.size() - this.stroke()) / 2);
  protected readonly circumference = computed(() => 2 * Math.PI * this.radius());
  protected readonly offset = computed(
    () => this.circumference() * (1 - clampPercent(this.value(), this.max()) / 100),
  );
}

@Component({
  selector: 'dp-progress-bar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    role: 'progressbar',
    'aria-valuemin': '0',
    '[attr.aria-valuemax]': 'max()',
    '[attr.aria-valuenow]': 'value()',
    '[attr.aria-label]': 'label() || null',
    '[class]': "'dp-bar dp-bar--' + tone()",
    '[style.--bar-h.px]': 'height()',
  },
  template: `<span
    class="dp-bar__fill"
    [style.transform]="'scaleX(' + percent() / 100 + ')'"
  ></span>`,
  styles: `
    :host {
      display: block;
      height: var(--bar-h, 8px);
      border-radius: var(--radius-full);
      background: var(--surface-3);
      overflow: hidden;
    }
    .dp-bar__fill {
      display: block;
      height: 100%;
      border-radius: inherit;
      background: var(--bar);
      transform-origin: left center;
      transition: transform var(--dur-progress) var(--ease-out);
    }
    :host-context([dir='rtl']) .dp-bar__fill {
      transform-origin: right center;
    }
    :host(.dp-bar--primary) {
      --bar: var(--primary);
    }
    :host(.dp-bar--accent) {
      --bar: var(--accent);
    }
    :host(.dp-bar--success) {
      --bar: var(--olive);
    }
  `,
})
export class ProgressBar {
  readonly value = input<number>(0);
  readonly max = input<number>(100);
  readonly height = input<number>(8);
  readonly tone = input<ProgressTone>('primary');
  readonly label = input<string>('');

  protected readonly percent = computed(() => clampPercent(this.value(), this.max()));
}
