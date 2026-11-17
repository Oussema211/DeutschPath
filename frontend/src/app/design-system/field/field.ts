import {
  ChangeDetectionStrategy,
  Component,
  Directive,
  ElementRef,
  computed,
  inject,
  input,
} from '@angular/core';
import { Icon } from '../icon/icon';

let nextId = 0;

/**
 * Form field shell: label, projected control, hint and error, all wired for assistive tech.
 *
 *   <dp-field label="E-mail" [error]="emailError()">
 *     <input dpInput type="email" formControlName="email" autocomplete="email" />
 *   </dp-field>
 *
 * The parent decides when to show an error (e.g. after touch/submit) and passes the message.
 */
@Component({
  selector: 'dp-field',
  imports: [Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <label class="dp-field__label" [attr.for]="controlId">
      {{ label() }}
      @if (optionalText()) {
        <span class="dp-field__optional">({{ optionalText() }})</span>
      }
    </label>
    <div class="dp-field__control"><ng-content /></div>
    @if (error()) {
      <p class="dp-field__error dp-enter" [id]="errorId" role="alert">
        <dp-icon name="circle-alert" [size]="16" />
        <span>{{ error() }}</span>
      </p>
    } @else if (hint()) {
      <p class="dp-field__hint" [id]="hintId">{{ hint() }}</p>
    }
  `,
  styles: `
    :host {
      display: grid;
      gap: 6px;
    }
    .dp-field__label {
      font-size: var(--text-small);
      font-weight: 600;
      color: var(--ink);
    }
    .dp-field__optional {
      font-weight: 400;
      color: var(--muted);
      margin-inline-start: 4px;
    }
    .dp-field__hint,
    .dp-field__error {
      margin: 0;
      font-size: var(--text-small);
      line-height: 1.4;
    }
    .dp-field__hint {
      color: var(--muted);
    }
    .dp-field__error {
      display: flex;
      align-items: flex-start;
      gap: 6px;
      color: var(--danger);
    }
    .dp-field__error dp-icon {
      margin-top: 1px;
    }
  `,
})
export class Field {
  readonly label = input.required<string>();
  readonly hint = input<string>('');
  readonly error = input<string | null>(null);
  /** Text shown after the label, e.g. "facultatif". */
  readonly optionalText = input<string>('');

  private readonly uid = `dp-field-${++nextId}`;
  readonly controlId = `${this.uid}-control`;
  readonly hintId = `${this.uid}-hint`;
  readonly errorId = `${this.uid}-error`;

  readonly describedBy = computed(() => {
    if (this.error()) return this.errorId;
    if (this.hint()) return this.hintId;
    return null;
  });
}

/** Marks the native control inside <dp-field>; supplies id/aria wiring and shared styling. */
@Directive({
  selector: 'input[dpInput], textarea[dpInput], select[dpInput]',
  host: {
    '[id]': 'field?.controlId ?? null',
    '[attr.aria-describedby]': 'field?.describedBy() ?? null',
    '[attr.aria-invalid]': "field?.error() ? 'true' : null",
    '[class.dp-input]': "tag === 'INPUT'",
    '[class.dp-textarea]': "tag === 'TEXTAREA'",
    '[class.dp-select]': "tag === 'SELECT'",
  },
})
export class FieldInput {
  protected readonly field = inject(Field, { optional: true });
  protected readonly tag = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement.tagName;
}
