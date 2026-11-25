import { ChangeDetectionStrategy, Component } from '@angular/core';

// Sizing for all illustrations lives in base.css (.dp-illus).

/*
 * Original DeutschPath spot illustrations, drawn as inline SVG so they follow the theme tokens
 * (light/dark) and stay crisp at any size. Decorative: hidden from assistive tech.
 * Style rules: brand palette only, 2px ink-soft outlines, soft tonal shadows, no gradients.
 */

/** Signpost between Tunis and Berlin — used for "page not found" / "lost" states. */
@Component({
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { 'aria-hidden': 'true', class: 'dp-illus' },
  selector: 'dp-illus-signpost',
  template: `
    <svg viewBox="0 0 240 200" fill="none" xmlns="http://www.w3.org/2000/svg">
      <ellipse cx="120" cy="178" rx="96" ry="12" fill="var(--surface-3)" />
      <circle cx="196" cy="40" r="18" fill="var(--accent)" />
      <path
        d="M24 176c28-10 44-22 60-22s30 14 60 14 40-18 72-26"
        stroke="var(--line-strong)"
        stroke-width="3"
        stroke-linecap="round"
        stroke-dasharray="2 9"
      />
      <rect x="114" y="42" width="12" height="136" rx="4" fill="var(--ink-soft)" />
      <path d="M126 56h70l16 15-16 15h-70z" fill="var(--primary)" />
      <text
        x="164"
        y="76"
        text-anchor="middle"
        font-family="Bricolage Grotesque Variable, Inter Variable, system-ui, sans-serif"
        font-size="16"
        font-weight="600"
        fill="#fff"
      >
        Berlin
      </text>
      <path d="M114 96H46l-16 15 16 15h68z" fill="var(--terracotta)" />
      <text
        x="74"
        y="116"
        text-anchor="middle"
        font-family="Bricolage Grotesque Variable, Inter Variable, system-ui, sans-serif"
        font-size="16"
        font-weight="600"
        fill="#fff"
      >
        Tunis
      </text>
      <circle
        cx="120"
        cy="36"
        r="9"
        fill="var(--surface)"
        stroke="var(--ink-soft)"
        stroke-width="2"
      />
      <path
        d="M117 33.5a3 3 0 1 1 4.2 2.8c-.8.4-1.2 1-1.2 1.9v.6"
        stroke="var(--ink-soft)"
        stroke-width="1.8"
        stroke-linecap="round"
      />
      <circle cx="120" cy="41.3" r="1" fill="var(--ink-soft)" />
    </svg>
  `,
})
export class IllusSignpost {}

/** Stack of flashcards with a check — "all caught up" / no reviews due. */
@Component({
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { 'aria-hidden': 'true', class: 'dp-illus' },
  selector: 'dp-illus-cards-done',
  template: `
    <svg viewBox="0 0 240 200" fill="none" xmlns="http://www.w3.org/2000/svg">
      <ellipse cx="120" cy="180" rx="84" ry="10" fill="var(--surface-3)" />
      <rect
        x="52"
        y="54"
        width="128"
        height="104"
        rx="14"
        transform="rotate(-9 116 106)"
        fill="var(--surface-2)"
        stroke="var(--line-strong)"
        stroke-width="2"
      />
      <rect
        x="60"
        y="48"
        width="128"
        height="104"
        rx="14"
        transform="rotate(5 124 100)"
        fill="var(--surface)"
        stroke="var(--line-strong)"
        stroke-width="2"
      />
      <rect
        x="56"
        y="52"
        width="128"
        height="112"
        rx="14"
        fill="var(--surface)"
        stroke="var(--ink-soft)"
        stroke-width="2"
      />
      <rect x="72" y="72" width="22" height="8" rx="4" fill="var(--gender-der)" />
      <rect x="100" y="72" width="54" height="8" rx="4" fill="var(--surface-3)" />
      <rect x="72" y="88" width="22" height="8" rx="4" fill="var(--gender-die)" />
      <rect x="100" y="88" width="40" height="8" rx="4" fill="var(--surface-3)" />
      <rect x="72" y="104" width="22" height="8" rx="4" fill="var(--gender-das)" />
      <rect x="100" y="104" width="48" height="8" rx="4" fill="var(--surface-3)" />
      <circle cx="170" cy="150" r="24" fill="var(--olive)" />
      <path
        d="M159 150.5l7.5 7.5 15-15.5"
        stroke="#fff"
        stroke-width="4"
        stroke-linecap="round"
        stroke-linejoin="round"
      />
      <path d="M44 40l3 7 7 3-7 3-3 7-3-7-7-3 7-3z" fill="var(--accent)" />
      <path d="M200 64l2 4.5 4.5 2-4.5 2-2 4.5-2-4.5-4.5-2 4.5-2z" fill="var(--accent)" />
    </svg>
  `,
})
export class IllusCardsDone {}

/** Plug and cable — connection / server error states. */
@Component({
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { 'aria-hidden': 'true', class: 'dp-illus' },
  selector: 'dp-illus-offline',
  template: `
    <svg viewBox="0 0 240 200" fill="none" xmlns="http://www.w3.org/2000/svg">
      <ellipse cx="120" cy="176" rx="92" ry="10" fill="var(--surface-3)" />
      <path
        d="M20 128c30 0 40-30 70-30"
        stroke="var(--ink-soft)"
        stroke-width="4"
        stroke-linecap="round"
      />
      <path
        d="M220 128c-30 0-40 30-70 30"
        stroke="var(--ink-soft)"
        stroke-width="4"
        stroke-linecap="round"
      />
      <rect x="86" y="82" width="30" height="32" rx="8" fill="var(--primary)" />
      <path
        d="M116 90h12M116 106h12"
        stroke="var(--ink-soft)"
        stroke-width="4"
        stroke-linecap="round"
      />
      <rect
        x="138"
        y="138"
        width="30"
        height="40"
        rx="8"
        transform="rotate(180 153 158)"
        fill="var(--terracotta)"
      />
      <path d="M131 154h7" stroke="var(--ink-soft)" stroke-width="4" stroke-linecap="round" />
      <path
        d="M128 124l6-8M118 130l-2-10M138 132l9 2"
        stroke="var(--accent)"
        stroke-width="3"
        stroke-linecap="round"
      />
    </svg>
  `,
})
export class IllusOffline {}
