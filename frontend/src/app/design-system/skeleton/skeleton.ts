import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/** Loading placeholder. Hidden from assistive tech — pair with an aria-busy container. */
@Component({
  selector: 'dp-skeleton',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    'aria-hidden': 'true',
    '[style.width]': 'width()',
    '[style.height]': 'height()',
    '[style.border-radius]': 'radius()',
  },
  template: '',
  styles: `
    :host {
      display: block;
      background: linear-gradient(
        90deg,
        var(--surface-2) 0%,
        var(--surface-3) 40%,
        var(--surface-2) 80%
      );
      background-size: 300% 100%;
      animation: dp-shimmer 1.6s var(--ease-in-out) infinite;
    }
    @keyframes dp-shimmer {
      from {
        background-position: 100% 0;
      }
      to {
        background-position: -50% 0;
      }
    }
    @media (prefers-reduced-motion: reduce) {
      :host {
        animation: none;
        background: var(--surface-2);
      }
    }
  `,
})
export class Skeleton {
  readonly width = input<string>('100%');
  readonly height = input<string>('16px');
  readonly radius = input<string>('var(--radius-sm)');
}
