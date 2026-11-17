import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { I18nService } from '../../core/i18n/i18n.service';
import { Icon } from '../icon/icon';
import type { IconName } from '../icon/icon.registry';

export type BadgeTone =
  'neutral' | 'primary' | 'accent' | 'success' | 'warning' | 'danger' | 'violet';

@Component({
  selector: 'dp-badge',
  imports: [Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '[class]': "'dp-badge dp-badge--' + tone()" },
  template: `
    @if (icon()) {
      <dp-icon [name]="icon()!" [size]="14" />
    }
    <ng-content />
  `,
  styles: `
    :host {
      display: inline-flex;
      align-items: center;
      gap: 4px;
      padding: 3px 10px;
      border-radius: var(--radius-full);
      font-size: var(--text-caption);
      font-weight: 600;
      line-height: 1.4;
      white-space: nowrap;
      background: var(--b-bg);
      color: var(--b-fg);
    }
    :host(.dp-badge--neutral) {
      --b-bg: var(--surface-2);
      --b-fg: var(--ink-soft);
    }
    :host(.dp-badge--primary) {
      --b-bg: var(--primary-soft);
      --b-fg: var(--primary);
    }
    :host(.dp-badge--accent) {
      --b-bg: var(--accent);
      --b-fg: var(--accent-ink);
    }
    :host(.dp-badge--success) {
      --b-bg: var(--olive-soft);
      --b-fg: var(--olive);
    }
    :host(.dp-badge--warning) {
      --b-bg: var(--accent-soft);
      --b-fg: var(--ink);
    }
    :host(.dp-badge--danger) {
      --b-bg: var(--danger-soft);
      --b-fg: var(--danger);
    }
    :host(.dp-badge--violet) {
      --b-bg: var(--violet-soft);
      --b-fg: var(--violet);
    }
  `,
})
export class Badge {
  readonly tone = input<BadgeTone>('neutral');
  readonly icon = input<IconName | undefined>(undefined);
}

export type CefrLevel = 'A0' | 'A1' | 'A2' | 'B1' | 'B2';

/** Level emblem. Each level has a fixed hue progression (blue → violet → saffron). */
@Component({
  selector: 'dp-level-badge',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    '[class]': "'dp-level dp-level--' + level().toLowerCase() + ' dp-level--' + size()",
    role: 'img',
    '[attr.aria-label]': 'ariaLabel()',
  },
  template: `{{ level() }}`,
  styles: `
    :host {
      display: inline-grid;
      place-items: center;
      font-family: var(--font-display);
      font-weight: 700;
      letter-spacing: -0.02em;
      border-radius: 10px;
      color: #fff;
      background: var(--lvl);
      box-shadow: inset 0 -2px 0 rgb(0 0 0 / 0.15);
      direction: ltr;
    }
    :host(.dp-level--sm) {
      width: 32px;
      height: 26px;
      font-size: 0.8125rem;
      border-radius: 8px;
    }
    :host(.dp-level--md) {
      width: 44px;
      height: 36px;
      font-size: 1rem;
    }
    :host(.dp-level--lg) {
      width: 64px;
      height: 52px;
      font-size: 1.375rem;
      border-radius: 14px;
    }
    :host(.dp-level--a0) {
      --lvl: #5b6b8c;
    }
    :host(.dp-level--a1) {
      --lvl: #1b5fd9;
    }
    :host(.dp-level--a2) {
      --lvl: #3d4fd0;
    }
    :host(.dp-level--b1) {
      --lvl: #6d44c9;
    }
    :host(.dp-level--b2) {
      --lvl: #9a6212;
    }
  `,
})
export class LevelBadge {
  readonly level = input.required<CefrLevel>();
  readonly size = input<'sm' | 'md' | 'lg'>('md');

  private readonly i18n = inject(I18nService);
  protected readonly ariaLabel = computed(() =>
    this.i18n.t('level.label', { level: this.level() }),
  );
}

export type GermanGender = 'der' | 'die' | 'das' | 'pl';

/**
 * German article chip, color-coded by gender. The article text is always shown, so color is
 * never the only signal; `pattern` adds a texture for color-blind users.
 */
@Component({
  selector: 'dp-gender-tag',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    '[class]': "'dp-gender dp-gender--' + gender()",
    lang: 'de',
    dir: 'ltr',
  },
  template: `{{ article() }}`,
  styles: `
    :host {
      display: inline-flex;
      align-items: center;
      padding: 1px 8px;
      border-radius: 6px;
      font-family: var(--font-display);
      font-style: italic;
      font-weight: 600;
      font-size: 0.9em;
      color: var(--g);
      background: color-mix(in srgb, var(--g) 12%, transparent);
      border-inline-start: 3px solid var(--g);
    }
    :host(.dp-gender--der) {
      --g: var(--gender-der);
    }
    :host(.dp-gender--die) {
      --g: var(--gender-die);
    }
    :host(.dp-gender--das) {
      --g: var(--gender-das);
    }
    :host(.dp-gender--pl) {
      --g: var(--gender-plural);
      border-inline-start-style: double;
    }
    :host(.dp-gender--die) {
      border-inline-start-style: dashed;
    }
    :host(.dp-gender--das) {
      border-inline-start-style: dotted;
    }
  `,
})
export class GenderTag {
  readonly gender = input.required<GermanGender>();
  protected readonly article = computed(() =>
    this.gender() === 'pl' ? 'die (Pl.)' : this.gender(),
  );
}
