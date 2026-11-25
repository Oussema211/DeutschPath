import { ChangeDetectionStrategy, Component } from '@angular/core';

/**
 * Enhanced hero illustration: Tunis → Berlin path with atmospheric depth, stars, and golden glow.
 */
@Component({
  selector: 'dp-illus-hero-journey',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { 'aria-hidden': 'true', class: 'dp-illus' },
  template: `
    <svg viewBox="0 0 560 420" fill="none" xmlns="http://www.w3.org/2000/svg">
      <defs>
        <radialGradient id="skyGrad" cx="70%" cy="20%" r="60%">
          <stop offset="0%" stop-color="var(--primary-soft)" stop-opacity="0.5" />
          <stop offset="100%" stop-color="var(--paper)" stop-opacity="0" />
        </radialGradient>
        <radialGradient id="sunGlow" cx="50%" cy="50%" r="50%">
          <stop offset="0%" stop-color="var(--accent)" stop-opacity="0.9" />
          <stop offset="60%" stop-color="var(--accent)" stop-opacity="0.3" />
          <stop offset="100%" stop-color="var(--accent)" stop-opacity="0" />
        </radialGradient>
        <filter id="softGlow" x="-50%" y="-50%" width="200%" height="200%">
          <feGaussianBlur in="SourceGraphic" stdDeviation="3" result="blur" />
          <feMerge><feMergeNode in="blur"/><feMergeNode in="SourceGraphic"/></feMerge>
        </filter>
        <filter id="dropShadow" x="-20%" y="-20%" width="140%" height="140%">
          <feDropShadow dx="0" dy="4" stdDeviation="6" flood-color="var(--ink)" flood-opacity="0.1" />
        </filter>
        <linearGradient id="pathGrad" x1="0%" y1="0%" x2="100%" y2="0%">
          <stop offset="0%" stop-color="var(--primary)" />
          <stop offset="100%" stop-color="var(--violet)" />
        </linearGradient>
        <linearGradient id="groundGrad" x1="0%" y1="0%" x2="0%" y2="100%">
          <stop offset="0%" stop-color="var(--surface-3)" />
          <stop offset="100%" stop-color="var(--surface-2)" stop-opacity="0.3" />
        </linearGradient>
      </defs>

      <!-- sky atmosphere -->
      <rect x="0" y="0" width="560" height="420" fill="url(#skyGrad)" />

      <!-- stars -->
      <g opacity="0.6">
        <circle cx="80" cy="40" r="1.2" fill="var(--accent)" opacity="0.8" />
        <circle cx="140" cy="22" r="1" fill="var(--ink-soft)" opacity="0.5" />
        <circle cx="220" cy="38" r="1.4" fill="var(--accent)" opacity="0.7" />
        <circle cx="310" cy="18" r="1" fill="var(--ink-soft)" opacity="0.4" />
        <circle cx="380" cy="34" r="1.2" fill="var(--accent)" opacity="0.6" />
      </g>

      <!-- ground -->
      <ellipse cx="280" cy="392" rx="248" ry="16" fill="url(#groundGrad)" />

      <!-- sun with atmospheric glow -->
      <circle cx="470" cy="78" r="68" fill="url(#sunGlow)" />
      <circle cx="470" cy="78" r="38" fill="var(--accent)" opacity="0.18" />
      <circle cx="470" cy="78" r="28" fill="var(--accent)" opacity="0.5" />
      <circle cx="470" cy="78" r="18" fill="var(--accent)" />

      <!-- Tunis: blue doorway in a whitewashed wall -->
      <g filter="url(#dropShadow)">
        <rect x="34" y="210" width="130" height="176" rx="8"
          fill="var(--surface)" stroke="var(--line-strong)" stroke-width="1.5" />
        <!-- wall texture lines -->
        <line x1="34" y1="240" x2="164" y2="240" stroke="var(--line)" stroke-width="0.5" />
        <line x1="34" y1="270" x2="164" y2="270" stroke="var(--line)" stroke-width="0.5" />
        <line x1="34" y1="300" x2="164" y2="300" stroke="var(--line)" stroke-width="0.5" />
        <!-- arched door -->
        <path d="M64 386V292a35 35 0 0 1 70 0v94z" fill="var(--primary)" />
        <path d="M74 386V296a25 25 0 0 1 50 0v90z"
          fill="none" stroke="#fff" stroke-opacity="0.3" stroke-width="1.5" />
        <!-- door ornament dots -->
        <g fill="#fff" fill-opacity="0.7">
          <circle cx="86" cy="318" r="2.5" /><circle cx="99" cy="318" r="2.5" /><circle cx="112" cy="318" r="2.5" />
          <circle cx="86" cy="332" r="2.5" /><circle cx="99" cy="332" r="2.5" /><circle cx="112" cy="332" r="2.5" />
          <circle cx="86" cy="346" r="2.5" /><circle cx="99" cy="346" r="2.5" /><circle cx="112" cy="346" r="2.5" />
        </g>
        <!-- side pillars -->
        <rect x="44" y="232" width="22" height="32" rx="11" fill="var(--primary)" opacity="0.9" />
        <rect x="132" y="232" width="22" height="32" rx="11" fill="var(--primary)" opacity="0.9" />
        <!-- top rail -->
        <path d="M28 210h142" stroke="var(--line-strong)" stroke-width="2.5" stroke-linecap="round" />
        <!-- label -->
        <text x="99" y="200" text-anchor="middle"
          font-family="Bricolage Grotesque Variable, Inter Variable, system-ui, sans-serif" font-size="14" font-weight="600"
          fill="var(--ink-soft)" letter-spacing="-0.01em">Tunis</text>
      </g>

      <!-- Berlin: Brandenburg Gate with more detail -->
      <g filter="url(#dropShadow)">
        <!-- entablature -->
        <rect x="390" y="234" width="144" height="13" rx="3" fill="var(--ink-soft)" />
        <rect x="400" y="220" width="124" height="16" rx="3" fill="var(--ink-soft)" />
        <!-- quadriga base -->
        <path d="M442 204h40l9 16h-58z" fill="var(--ink-soft)" />
        <!-- columns -->
        <g fill="var(--ink-soft)">
          <rect x="396" y="247" width="13" height="139" rx="2" />
          <rect x="424" y="247" width="13" height="139" rx="2" />
          <rect x="454" y="247" width="13" height="139" rx="2" />
          <rect x="484" y="247" width="13" height="139" rx="2" />
          <rect x="512" y="247" width="13" height="139" rx="2" />
        </g>
        <!-- column capitals -->
        <g fill="var(--ink)">
          <rect x="393" y="244" width="19" height="4" rx="2" />
          <rect x="421" y="244" width="19" height="4" rx="2" />
          <rect x="451" y="244" width="19" height="4" rx="2" />
          <rect x="481" y="244" width="19" height="4" rx="2" />
          <rect x="509" y="244" width="19" height="4" rx="2" />
        </g>
        <text x="462" y="192" text-anchor="middle"
          font-family="Bricolage Grotesque Variable, Inter Variable, system-ui, sans-serif" font-size="14" font-weight="600"
          fill="var(--ink-soft)" letter-spacing="-0.01em">Berlin</text>
      </g>

      <!-- dotted trail (the road not yet taken) -->
      <path
        d="M134 370C200 370 196 300 260 300S300 240 352 236s60-30 86-78"
        stroke="var(--line-strong)"
        stroke-width="3.5"
        stroke-linecap="round"
        stroke-dasharray="1 11"
        opacity="0.5"
      />

      <!-- the animated path -->
      <path
        class="hj-path"
        pathLength="1"
        d="M134 370C200 370 196 300 260 300S300 240 352 236s60-30 86-78"
        stroke="url(#pathGrad)"
        stroke-width="5"
        stroke-linecap="round"
        filter="url(#softGlow)"
      />

      <!-- milestone markers -->
      <g font-family="Inter Variable, system-ui, sans-serif"
         font-size="11" font-weight="800" text-anchor="middle">
        <g class="hj-m" style="--d: 0.1s">
          <circle cx="134" cy="370" r="16"
            fill="var(--surface)" stroke="var(--primary)" stroke-width="3" />
          <circle cx="134" cy="370" r="10"
            fill="var(--primary)" opacity="0.15" />
          <text x="134" y="374" fill="var(--primary)">A0</text>
        </g>
        <g class="hj-m" style="--d: 0.4s">
          <circle cx="232" cy="318" r="16"
            fill="var(--surface)" stroke="var(--primary)" stroke-width="3" />
          <text x="232" y="322" fill="var(--primary)">A1</text>
        </g>
        <g class="hj-m" style="--d: 0.7s">
          <circle cx="300" cy="270" r="16"
            fill="var(--surface)" stroke="var(--primary)" stroke-width="3" />
          <text x="300" y="274" fill="var(--primary)">A2</text>
        </g>
        <g class="hj-m" style="--d: 1.0s">
          <circle cx="372" cy="226" r="16"
            fill="var(--surface)" stroke="var(--violet)" stroke-width="3" />
          <text x="372" y="230" fill="var(--violet)">B1</text>
        </g>
        <g class="hj-m" style="--d: 1.3s">
          <!-- B2 star destination with golden glow -->
          <circle cx="438" cy="158" r="22" fill="var(--accent)"
            filter="url(#softGlow)" />
          <circle cx="438" cy="158" r="30" fill="var(--accent)" opacity="0.2" />
          <text x="438" y="163" fill="var(--accent-ink)">B2</text>
        </g>
      </g>
    </svg>
  `,
  styles: `
    .hj-path {
      stroke-dasharray: 1;
      stroke-dashoffset: 1;
      animation: hj-draw 1.8s cubic-bezier(0.22, 1, 0.36, 1) 0.3s forwards;
    }
    .hj-m {
      opacity: 0;
      transform-box: fill-box;
      transform-origin: center;
      animation: hj-pop 0.55s cubic-bezier(0.34, 1.56, 0.64, 1) var(--d) forwards;
    }
    @keyframes hj-draw {
      to { stroke-dashoffset: 0; }
    }
    @keyframes hj-pop {
      from { opacity: 0; transform: scale(0.4); }
      to   { opacity: 1; transform: scale(1); }
    }
    @media (prefers-reduced-motion: reduce) {
      .hj-path { stroke-dashoffset: 0; animation: none; }
      .hj-m    { opacity: 1; animation: none; }
    }
  `,
})
export class IllusHeroJourney {}
