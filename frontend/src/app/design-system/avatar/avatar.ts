import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

const HUES = ['#1b5fd9', '#6d44c9', '#26784b', '#b9502d', '#9a6212', '#3d4fd0'];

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
