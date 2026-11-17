import { ChangeDetectionStrategy, Component } from '@angular/core';

/**
 * Original hero illustration: a path drawn from a Sidi Bou Said-style doorway (Tunis) to a
 * Brandenburg-gate silhouette (Berlin), with CEFR milestones. Theme-aware via CSS tokens.
 * The path draws itself once on load (disabled under reduced motion via global rules).
 */
@Component({
  selector: 'dp-illus-hero-journey',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { 'aria-hidden': 'true', class: 'dp-illus' },
  template: `
    <svg viewBox="0 0 560 420" fill="none" xmlns="http://www.w3.org/2000/svg">
      <!-- ground -->
      <ellipse cx="280" cy="392" rx="250" ry="18" fill="var(--surface-3)" />
      <!-- sun -->
      <circle cx="470" cy="78" r="34" fill="var(--accent)" />
      <circle cx="470" cy="78" r="52" fill="var(--accent)" opacity="0.15" />

      <!-- Tunis: blue doorway in a white wall -->
      <g>
        <rect
          x="34"
          y="214"
          width="130"
          height="172"
          rx="6"
          fill="var(--surface)"
          stroke="var(--ink-soft)"
          stroke-width="2"
        />
        <path d="M64 386V290a35 35 0 0 1 70 0v96z" fill="var(--primary)" />
        <path
          d="M74 386V294a25 25 0 0 1 50 0v92z"
          fill="none"
          stroke="#fff"
          stroke-opacity="0.45"
          stroke-width="2"
        />
        <g fill="#fff" fill-opacity="0.75">
          <circle cx="86" cy="320" r="2.4" />
          <circle cx="99" cy="320" r="2.4" />
          <circle cx="112" cy="320" r="2.4" />
          <circle cx="86" cy="334" r="2.4" />
          <circle cx="99" cy="334" r="2.4" />
          <circle cx="112" cy="334" r="2.4" />
          <circle cx="86" cy="348" r="2.4" />
          <circle cx="99" cy="348" r="2.4" />
          <circle cx="112" cy="348" r="2.4" />
        </g>
        <rect x="44" y="236" width="22" height="30" rx="11" fill="var(--primary)" opacity="0.85" />
        <rect x="132" y="236" width="22" height="30" rx="11" fill="var(--primary)" opacity="0.85" />
        <path d="M28 214h142" stroke="var(--ink-soft)" stroke-width="3" stroke-linecap="round" />
        <text
          x="99"
          y="206"
          text-anchor="middle"
          font-family="Fraunces Variable, Georgia, serif"
          font-size="15"
          font-weight="600"
          fill="var(--ink-soft)"
        >
          Tunis
        </text>
      </g>

      <!-- Berlin: gate silhouette -->
      <g>
        <rect x="392" y="236" width="140" height="14" rx="3" fill="var(--ink-soft)" />
        <rect x="402" y="222" width="120" height="16" rx="3" fill="var(--ink-soft)" />
        <path d="M444 206h36l8 16h-52z" fill="var(--ink-soft)" />
        <g fill="var(--ink-soft)">
          <rect x="398" y="250" width="12" height="136" rx="2" />
          <rect x="426" y="250" width="12" height="136" rx="2" />
          <rect x="456" y="250" width="12" height="136" rx="2" />
          <rect x="486" y="250" width="12" height="136" rx="2" />
          <rect x="514" y="250" width="12" height="136" rx="2" />
        </g>
        <text
          x="462"
          y="196"
          text-anchor="middle"
          font-family="Fraunces Variable, Georgia, serif"
          font-size="15"
          font-weight="600"
          fill="var(--ink-soft)"
        >
          Berlin
        </text>
      </g>

      <!-- the path -->
      <path
        class="hj-trail"
        d="M134 370C200 370 196 300 260 300S300 240 352 236s60-30 86-78"
        stroke="var(--line-strong)"
        stroke-width="4"
        stroke-linecap="round"
        stroke-dasharray="1 12"
      />
      <path
        class="hj-path"
        pathLength="1"
        d="M134 370C200 370 196 300 260 300S300 240 352 236s60-30 86-78"
        stroke="var(--primary)"
        stroke-width="5"
        stroke-linecap="round"
      />

      <!-- milestones -->
      <g
        font-family="Inter Variable, system-ui, sans-serif"
        font-size="12"
        font-weight="700"
        text-anchor="middle"
      >
        <g class="hj-m" style="--d: 0.15s">
          <circle
            cx="134"
            cy="370"
            r="15"
            fill="var(--surface)"
            stroke="var(--primary)"
            stroke-width="3"
          />
          <text x="134" y="374" fill="var(--primary)">A0</text>
        </g>
        <g class="hj-m" style="--d: 0.45s">
          <circle
            cx="232"
            cy="318"
            r="15"
            fill="var(--surface)"
            stroke="var(--primary)"
            stroke-width="3"
          />
          <text x="232" y="322" fill="var(--primary)">A1</text>
        </g>
        <g class="hj-m" style="--d: 0.75s">
          <circle
            cx="300"
            cy="270"
            r="15"
            fill="var(--surface)"
            stroke="var(--primary)"
            stroke-width="3"
          />
          <text x="300" y="274" fill="var(--primary)">A2</text>
        </g>
        <g class="hj-m" style="--d: 1.05s">
          <circle
            cx="372"
            cy="226"
            r="15"
            fill="var(--surface)"
            stroke="var(--violet)"
            stroke-width="3"
          />
          <text x="372" y="230" fill="var(--violet)">B1</text>
        </g>
        <g class="hj-m" style="--d: 1.35s">
          <circle cx="438" cy="158" r="18" fill="var(--accent)" />
          <text x="438" y="162" fill="var(--accent-ink)">B2</text>
        </g>
      </g>
    </svg>
  `,
  styles: `
    .hj-path {
      stroke-dasharray: 1;
      stroke-dashoffset: 1;
      animation: hj-draw 1.6s var(--ease-in-out) 0.2s forwards;
    }
    .hj-m {
      opacity: 0;
      transform-box: fill-box;
      transform-origin: center;
      animation: hj-pop 0.5s var(--ease-spring) var(--d) forwards;
    }
    @keyframes hj-draw {
      to {
        stroke-dashoffset: 0;
      }
    }
    @keyframes hj-pop {
      from {
        opacity: 0;
        transform: scale(0.6);
      }
      to {
        opacity: 1;
        transform: scale(1);
      }
    }
    @media (prefers-reduced-motion: reduce) {
      .hj-path {
        stroke-dashoffset: 0;
        animation: none;
      }
      .hj-m {
        opacity: 1;
        animation: none;
      }
    }
  `,
})
export class IllusHeroJourney {}
