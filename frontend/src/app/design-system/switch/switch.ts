import { ChangeDetectionStrategy, Component, forwardRef, model, signal } from '@angular/core';
import { NG_VALUE_ACCESSOR, type ControlValueAccessor } from '@angular/forms';

let nextId = 0;

/** Accessible toggle (role="switch"). Works with forms or standalone via [(checked)]. */
@Component({
  selector: 'dp-switch',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [{ provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => Switch), multi: true }],
  template: `
    <button
      type="button"
      role="switch"
      class="dp-switch"
      [attr.aria-checked]="checked()"
      [attr.aria-labelledby]="labelId"
      [disabled]="isDisabled()"
      (click)="toggle()"
    >
      <span class="dp-switch__thumb"></span>
    </button>
    <span class="dp-switch__label" [id]="labelId" (click)="toggle()"><ng-content /></span>
  `,
  styles: `
    :host {
      display: inline-flex;
      align-items: center;
      gap: 12px;
    }
    .dp-switch {
      position: relative;
      width: 46px;
      height: 28px;
      flex-shrink: 0;
      border: none;
      border-radius: var(--radius-full);
      background: var(--line-strong);
      cursor: pointer;
      padding: 0;
      transition: background-color var(--dur-base) var(--ease-out);
    }
    .dp-switch[aria-checked='true'] {
      background: var(--primary);
    }
    .dp-switch:focus-visible {
      outline: none;
      box-shadow: var(--focus-ring);
    }
    .dp-switch:disabled {
      opacity: 0.5;
      cursor: not-allowed;
    }
    .dp-switch__thumb {
      position: absolute;
      top: 3px;
      inset-inline-start: 3px;
      width: 22px;
      height: 22px;
      border-radius: 50%;
      background: #fff;
      box-shadow: 0 1px 3px rgb(0 0 0 / 0.25);
      transition: transform var(--dur-base) var(--ease-spring);
    }
    .dp-switch[aria-checked='true'] .dp-switch__thumb {
      transform: translateX(18px);
    }
    :host-context([dir='rtl']) .dp-switch[aria-checked='true'] .dp-switch__thumb {
      transform: translateX(-18px);
    }
    .dp-switch__label {
      cursor: pointer;
      user-select: none;
    }
  `,
})
export class Switch implements ControlValueAccessor {
  /** Two-way bindable: [(checked)]. Also driven by forms through ControlValueAccessor. */
  readonly checked = model<boolean>(false);
  protected readonly isDisabled = signal(false);
  protected readonly labelId = `dp-switch-${++nextId}-label`;

  private onChange: (v: boolean) => void = () => {};
  private onTouched: () => void = () => {};

  protected toggle(): void {
    if (this.isDisabled()) return;
    const next = !this.checked();
    this.checked.set(next);
    this.onChange(next);
    this.onTouched();
  }

  writeValue(v: boolean | null): void {
    this.checked.set(!!v);
  }
  registerOnChange(fn: (v: boolean) => void): void {
    this.onChange = fn;
  }
  registerOnTouched(fn: () => void): void {
    this.onTouched = fn;
  }
  setDisabledState(disabled: boolean): void {
    this.isDisabled.set(disabled);
  }
}
