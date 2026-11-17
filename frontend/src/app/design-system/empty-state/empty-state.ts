import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/**
 * Empty / error / zero-data state. Illustration and actions are projected:
 *   <dp-empty-state title="…" message="…">
 *     <img dpEmptyArt src="/illustrations/empty-reviews.svg" alt="" />
 *     <button dpButton dpEmptyAction>…</button>
 *   </dp-empty-state>
 */
@Component({
  selector: 'dp-empty-state',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '[class.dp-empty--compact]': 'compact()' },
  template: `
    <div class="dp-empty__art"><ng-content select="[dpEmptyArt]" /></div>
    <h2 class="dp-empty__title">{{ title() }}</h2>
    @if (message()) {
      <p class="dp-empty__msg">{{ message() }}</p>
    }
    <div class="dp-empty__actions"><ng-content select="[dpEmptyAction]" /></div>
    <ng-content />
  `,
  styles: `
    :host {
      display: flex;
      flex-direction: column;
      align-items: center;
      text-align: center;
      padding: 48px 24px;
      gap: 8px;
    }
    .dp-empty__art:empty,
    .dp-empty__actions:empty {
      display: none;
    }
    .dp-empty__art {
      width: min(220px, 60vw);
      margin-bottom: 12px;
    }
    .dp-empty__art ::ng-deep img,
    .dp-empty__art ::ng-deep svg {
      width: 100%;
      height: auto;
      display: block;
    }
    .dp-empty__title {
      margin: 0;
      font-family: var(--font-display);
      font-size: var(--text-h3);
      font-weight: 600;
      letter-spacing: -0.01em;
    }
    .dp-empty__msg {
      margin: 0;
      max-width: 44ch;
      color: var(--muted);
    }
    .dp-empty__actions {
      display: flex;
      flex-wrap: wrap;
      justify-content: center;
      gap: 12px;
      margin-top: 16px;
    }
    :host(.dp-empty--compact) {
      padding: 24px 16px;
    }
    :host(.dp-empty--compact) .dp-empty__art {
      width: 120px;
    }
  `,
})
export class EmptyState {
  readonly title = input.required<string>();
  readonly message = input<string>('');
  readonly compact = input<boolean>(false);
}
