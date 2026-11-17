import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/**
 * DeutschPath mark: a winding path (the guided journey) rising from a Mediterranean-blue
 * tile to a saffron destination point. Wordmark set in Fraunces.
 */
@Component({
  selector: 'dp-logo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '[style.--logo-h.px]': 'height()' },
  template: `
    <svg class="dp-logo__mark" viewBox="0 0 40 40" aria-hidden="true" focusable="false">
      <rect width="40" height="40" rx="11" fill="var(--logo-tile, var(--primary))" />
      <path
        d="M10 30.5c0-5.2 4-6.6 9.2-6.6h3.6c3.4 0 5.7-1.7 5.7-4.8 0-3-2.3-4.7-5.7-4.7H17"
        fill="none"
        stroke="#fff"
        stroke-width="3.2"
        stroke-linecap="round"
        class="dp-logo__path"
      />
      <circle cx="14.5" cy="14.4" r="4.4" fill="#f2a93b" />
    </svg>
    @if (wordmark()) {
      <span class="dp-logo__word">Deutsch<span>Path</span></span>
    }
  `,
  styles: `
    :host {
      display: inline-flex;
      align-items: center;
      gap: 10px;
      direction: ltr;
      color: var(--ink);
    }
    .dp-logo__mark {
      width: var(--logo-h, 32px);
      height: var(--logo-h, 32px);
      flex-shrink: 0;
    }
    .dp-logo__word {
      font-family: var(--font-display);
      font-weight: 650;
      font-size: calc(var(--logo-h, 32px) * 0.66);
      letter-spacing: -0.02em;
      line-height: 1;
    }
    .dp-logo__word span {
      color: var(--primary);
    }
  `,
})
export class Logo {
  readonly height = input<number>(32);
  readonly wordmark = input<boolean>(true);
}
