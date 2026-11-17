import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  ViewEncapsulation,
  computed,
  inject,
  input,
} from '@angular/core';
import { Icon } from '../icon/icon';
import type { IconName } from '../icon/icon.registry';

export type ButtonVariant = 'primary' | 'secondary' | 'ghost' | 'accent' | 'danger';
export type ButtonSize = 'sm' | 'md' | 'lg';

/**
 * Attribute component so it always renders a real <button> or <a>:
 *   <button dpButton (click)="save()">Save</button>
 *   <a dpButton routerLink="/app/path">Open path</a>
 * `loading` disables the button and announces busy state.
 */
@Component({
  selector: 'button[dpButton], a[dpButton]',
  imports: [Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  encapsulation: ViewEncapsulation.None,
  host: {
    '[class]': 'classes()',
    '[attr.aria-busy]': "loading() ? 'true' : null",
    '[attr.disabled]': "isButton && (disabled() || loading()) ? '' : null",
    '[attr.aria-disabled]': "!isButton && disabled() ? 'true' : null",
    '[attr.tabindex]': "!isButton && disabled() ? '-1' : null",
    '(click)': 'guardClick($event)',
  },
  template: `
    @if (loading()) {
      <dp-icon name="loader" [size]="iconSize()" class="dp-btn__spinner" />
    } @else if (icon()) {
      <dp-icon [name]="icon()!" [size]="iconSize()" />
    }
    <!-- Single projection slot: Angular only projects into one unconditional <ng-content>. -->
    <span [class]="iconOnly() ? 'dp-sr-only' : 'dp-btn__label'"><ng-content /></span>
    @if (trailingIcon() && !loading()) {
      <dp-icon [name]="trailingIcon()!" [size]="iconSize()" class="dp-btn__trailing" />
    }
  `,
  styleUrl: './button.css',
})
export class Button {
  readonly variant = input<ButtonVariant>('primary');
  readonly size = input<ButtonSize>('md');
  readonly icon = input<IconName | undefined>(undefined);
  readonly trailingIcon = input<IconName | undefined>(undefined);
  /** Visually hides the label (still read by screen readers). */
  readonly iconOnly = input<boolean>(false);
  readonly block = input<boolean>(false);
  readonly loading = input<boolean>(false);
  readonly disabled = input<boolean>(false);

  protected readonly isButton =
    inject<ElementRef<HTMLElement>>(ElementRef).nativeElement.tagName === 'BUTTON';

  /** Disabled/loading links must not navigate. */
  protected guardClick(event: Event): void {
    if (!this.isButton && (this.disabled() || this.loading())) {
      event.preventDefault();
      event.stopImmediatePropagation();
    }
  }

  protected readonly iconSize = computed(() => ({ sm: 16, md: 18, lg: 20 })[this.size()]);
  protected readonly classes = computed(() =>
    [
      'dp-btn',
      `dp-btn--${this.variant()}`,
      `dp-btn--${this.size()}`,
      this.iconOnly() ? 'dp-btn--icon-only' : '',
      this.block() ? 'dp-btn--block' : '',
    ]
      .filter(Boolean)
      .join(' '),
  );
}
