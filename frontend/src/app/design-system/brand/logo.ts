import { ChangeDetectionStrategy, Component, input } from '@angular/core';

let nextId = 0;

/**
 * DeutschPath mark: a winding path (the guided journey) on an indigo→violet tile, ending at an
 * amber destination point. Gradient ids are unique per instance: several logos can be on the page
 * and a hidden one (display:none) must not own the gradient the visible one references.
 */
@Component({
  selector: 'dp-logo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '[style.--logo-h.px]': 'height()' },
  template: `
    <svg class="dp-logo__mark" viewBox="0 0 40 40" aria-hidden="true" focusable="false">
      <defs>
        <linearGradient [attr.id]="gid" x1="0" y1="0" x2="40" y2="40" gradientUnits="userSpaceOnUse">
          <stop offset="0" stop-color="#5b5bf6" />
          <stop offset="0.55" stop-color="#7c3aed" />
          <stop offset="1" stop-color="#b23ad8" />
        </linearGradient>
        <radialGradient [attr.id]="hid" cx="0.3" cy="0.2" r="0.9">
          <stop offset="0" stop-color="#ffffff" stop-opacity="0.35" />
          <stop offset="0.6" stop-color="#ffffff" stop-opacity="0" />
        </radialGradient>
      </defs>
      <rect width="40" height="40" rx="12" [attr.fill]="'url(#' + gid + ')'" />
      <rect width="40" height="40" rx="12" [attr.fill]="'url(#' + hid + ')'" />
      <path
        d="M10 30.5c0-5.2 4-6.6 9.2-6.6h3.6c3.4 0 5.7-1.7 5.7-4.8 0-3-2.3-4.7-5.7-4.7H17"
        fill="none"
        stroke="#ffffff"
        stroke-width="3.4"
        stroke-linecap="round"
      />
      <circle cx="14.5" cy="14.4" r="4.6" fill="#ffbe3d" />
      <circle cx="13.4" cy="13.2" r="1.4" fill="#fff6dd" />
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
      color: var(--logo-word, var(--ink));
      user-select: none;
    }
    .dp-logo__mark {
      width: var(--logo-h, 32px);
      height: var(--logo-h, 32px);
      flex-shrink: 0;
      filter: drop-shadow(0 4px 10px rgb(91 91 246 / 0.35));
      transition: transform var(--dur-fast) var(--ease-spring);
    }
    :host:hover .dp-logo__mark {
      transform: scale(1.06) rotate(-3deg);
    }
    .dp-logo__word {
      font-family: var(--font-display);
      font-weight: 700;
      font-size: calc(var(--logo-h, 32px) * 0.66);
      letter-spacing: -0.035em;
      line-height: 1;
    }
    .dp-logo__word span {
      color: var(--logo-accent, var(--primary));
    }
  `,
})
export class Logo {
  readonly height = input<number>(32);
  readonly wordmark = input<boolean>(true);
  protected readonly gid = `dp-logo-g${++nextId}`;
  protected readonly hid = `dp-logo-h${nextId}`;
}
