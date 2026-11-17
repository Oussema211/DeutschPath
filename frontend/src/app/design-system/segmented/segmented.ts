import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  inject,
  input,
  model,
} from '@angular/core';
import { Icon } from '../icon/icon';
import type { IconName } from '../icon/icon.registry';

export interface SegmentOption<T extends string = string> {
  value: T;
  label: string;
  icon?: IconName;
}

let nextId = 0;

/**
 * Segmented control implemented as an ARIA radiogroup with roving tabindex
 * (arrow keys move & select, Home/End jump). Two-way bind with [(value)].
 */
@Component({
  selector: 'dp-segmented',
  imports: [Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    role: 'radiogroup',
    '[attr.aria-label]': 'label()',
    '(keydown)': 'onKeydown($event)',
  },
  template: `
    @for (opt of options(); track opt.value; let i = $index) {
      <button
        type="button"
        role="radio"
        class="dp-seg__opt"
        [id]="uid + '-' + i"
        [attr.aria-checked]="opt.value === value()"
        [attr.tabindex]="opt.value === value() ? 0 : -1"
        (click)="select(opt.value)"
      >
        @if (opt.icon) {
          <dp-icon [name]="opt.icon" [size]="16" />
        }
        <span>{{ opt.label }}</span>
      </button>
    }
  `,
  styles: `
    :host {
      display: inline-flex;
      gap: 2px;
      padding: 4px;
      background: var(--surface-2);
      border: 1px solid var(--line);
      border-radius: var(--radius-full);
    }
    .dp-seg__opt {
      display: inline-flex;
      align-items: center;
      gap: 6px;
      min-height: 36px;
      padding: 0 14px;
      border: none;
      border-radius: var(--radius-full);
      background: transparent;
      color: var(--muted);
      font: inherit;
      font-size: var(--text-small);
      font-weight: 600;
      cursor: pointer;
      transition:
        background-color var(--dur-base) var(--ease-out),
        color var(--dur-base) var(--ease-out),
        box-shadow var(--dur-base) var(--ease-out);
    }
    .dp-seg__opt:hover {
      color: var(--ink);
    }
    .dp-seg__opt[aria-checked='true'] {
      background: var(--surface);
      color: var(--ink);
      box-shadow: var(--shadow-1);
    }
    .dp-seg__opt:focus-visible {
      outline: none;
      box-shadow: var(--focus-ring);
    }
  `,
})
export class Segmented<T extends string = string> {
  readonly options = input.required<readonly SegmentOption<T>[]>();
  readonly value = model.required<T>();
  readonly label = input.required<string>();

  protected readonly uid = `dp-seg-${++nextId}`;
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  protected select(v: T): void {
    this.value.set(v);
  }

  protected onKeydown(event: KeyboardEvent): void {
    const opts = this.options();
    const current = opts.findIndex((o) => o.value === this.value());
    const rtl = getComputedStyle(this.host.nativeElement).direction === 'rtl';
    let next = current;
    switch (event.key) {
      case 'ArrowRight':
        next = current + (rtl ? -1 : 1);
        break;
      case 'ArrowLeft':
        next = current + (rtl ? 1 : -1);
        break;
      case 'ArrowDown':
        next = current + 1;
        break;
      case 'ArrowUp':
        next = current - 1;
        break;
      case 'Home':
        next = 0;
        break;
      case 'End':
        next = opts.length - 1;
        break;
      default:
        return;
    }
    event.preventDefault();
    next = (next + opts.length) % opts.length;
    this.select(opts[next].value);
    this.host.nativeElement.querySelector<HTMLButtonElement>(`#${this.uid}-${next}`)?.focus();
  }
}
