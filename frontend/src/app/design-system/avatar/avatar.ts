import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

const HUES = [
  'linear-gradient(135deg, #1a56d4, #103ba0)',
  'linear-gradient(135deg, #6638c0, #421e8e)',
  'linear-gradient(135deg, #22704a, #13462d)',
  'linear-gradient(135deg, #b44a28, #7a2d14)',
  'linear-gradient(135deg, #be7d14, #825208)',
  'linear-gradient(135deg, #384ec8, #1e2e94)',
];

/** Profile avatar: photo if provided, otherwise initials on a stable brand hue. */
@Component({
  selector: 'dp-avatar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    '[style.--av-size.px]': 'size()',
    '[style.--av-bg]': 'hue()',
  },
  template: `
    @if (src()) {
      <img [src]="src()" [alt]="name()" width="{{ size() }}" height="{{ size() }}" />
    } @else {
      <span role="img" [attr.aria-label]="name()">{{ initials() }}</span>
    }
  `,
  styles: `
    :host {
      display: inline-grid;
      place-items: center;
      width: var(--av-size);
      height: var(--av-size);
      flex-shrink: 0;
      border-radius: 50%;
      overflow: hidden;
      background: var(--av-bg);
      color: #fff;
      font-weight: 700;
      font-size: calc(var(--av-size) * 0.38);
      letter-spacing: 0.02em;
      box-shadow: 0 2px 8px -1px rgb(0 0 0 / 0.15), inset 0 1px 0 rgb(255 255 255 / 0.25);
      border: 2px solid var(--surface);
      transition: transform var(--dur-fast) var(--ease-spring);
      user-select: none;
    }
    :host:hover {
      transform: scale(1.06);
    }
    img {
      width: 100%;
      height: 100%;
      object-fit: cover;
    }
  `,
})
export class Avatar {
  readonly name = input.required<string>();
  readonly src = input<string | null>(null);
  readonly size = input<number>(40);

  protected readonly initials = computed(() => {
    const parts = this.name().trim().split(/\s+/).filter(Boolean);
    const letters = parts.length > 1 ? [parts[0], parts[parts.length - 1]] : parts;
    return letters.map((p) => [...p][0]?.toUpperCase() ?? '').join('') || '?';
  });

  protected readonly hue = computed(() => {
    let hash = 0;
    for (const ch of this.name()) hash = (hash * 31 + ch.codePointAt(0)!) | 0;
    return HUES[Math.abs(hash) % HUES.length];
  });
}
