import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  Renderer2,
  computed,
  effect,
  inject,
  input,
} from '@angular/core';
import { DIRECTIONAL_ICONS, ICONS, type IconName } from './icon.registry';

const SVG_NS = 'http://www.w3.org/2000/svg';

/**
 * Renders a Lucide icon as inline SVG (built with Renderer2 — no innerHTML, no sanitizer bypass).
 * Decorative by default (aria-hidden). Pass `label` when the icon carries meaning on its own.
 */
@Component({
  selector: 'dp-icon',
  template: '',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    class: 'dp-icon',
    '[class.dp-icon--directional]': 'directional()',
    '[attr.role]': "label() ? 'img' : null",
    '[attr.aria-label]': 'label() || null',
    '[attr.aria-hidden]': "label() ? null : 'true'",
    '[style.--dp-icon-size.px]': 'size()',
  },
  styles: `
    :host {
      display: inline-flex;
      flex-shrink: 0;
      width: var(--dp-icon-size, 20px);
      height: var(--dp-icon-size, 20px);
      line-height: 0;
    }
    :host ::ng-deep svg {
      width: 100%;
      height: 100%;
    }
  `,
})
export class Icon {
  readonly name = input.required<IconName>();
  readonly size = input<number>(20);
  readonly strokeWidth = input<number>(1.75);
  readonly label = input<string>('');

  protected readonly directional = computed(() => DIRECTIONAL_ICONS.has(this.name()));

  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly renderer = inject(Renderer2);

  constructor() {
    effect(() => {
      const nodes = ICONS[this.name()];
      const el = this.host.nativeElement;
      while (el.firstChild) this.renderer.removeChild(el, el.firstChild);

      const svg = this.renderer.createElement('svg', SVG_NS) as SVGElement;
      const attrs: Record<string, string> = {
        xmlns: SVG_NS,
        viewBox: '0 0 24 24',
        fill: 'none',
        stroke: 'currentColor',
        'stroke-width': String(this.strokeWidth()),
        'stroke-linecap': 'round',
        'stroke-linejoin': 'round',
        focusable: 'false',
      };
      for (const [k, v] of Object.entries(attrs)) this.renderer.setAttribute(svg, k, v);

      for (const [tag, nodeAttrs] of nodes) {
        const child = this.renderer.createElement(tag, SVG_NS);
        for (const [k, v] of Object.entries(nodeAttrs)) {
          if (v !== undefined) this.renderer.setAttribute(child, k, String(v));
        }
        this.renderer.appendChild(svg, child);
      }
      this.renderer.appendChild(el, svg);
    });
  }
}
