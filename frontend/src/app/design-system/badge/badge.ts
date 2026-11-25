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
      gap: 5px;
      padding: 4px 11px;
      border-radius: var(--radius-full);
      font-size: var(--text-caption);
      font-weight: 650;
      letter-spacing: 0.02em;
      line-height: 1.35;
      white-space: nowrap;
      background: var(--b-bg);
      color: var(--b-fg);
      border: 1px solid var(--b-border, transparent);
      box-shadow: 0 1px 2px rgb(0 0 0 / 0.04);
      transition: transform var(--dur-fast) var(--ease-spring);
    }
    :host:hover {
      transform: translateY(-1px);
    }
    :host(.dp-badge--neutral) {
      --b-bg: var(--surface-2);
      --b-fg: var(--ink-soft);
      --b-border: var(--line);
    }
    :host(.dp-badge--primary) {
      --b-bg: var(--primary-soft);
      --b-fg: var(--primary);
      --b-border: color-mix(in srgb, var(--primary) 22%, transparent);
    }
    :host(.dp-badge--accent) {
      --b-bg: var(--accent);
      --b-fg: var(--accent-ink);
      --b-border: color-mix(in srgb, var(--accent) 30%, transparent);
    }
    :host(.dp-badge--success) {
      --b-bg: var(--olive-soft);
      --b-fg: var(--olive);
      --b-border: color-mix(in srgb, var(--olive) 22%, transparent);
    }
    :host(.dp-badge--warning) {
      --b-bg: var(--accent-soft);
      --b-fg: var(--ink);
      --b-border: color-mix(in srgb, var(--accent) 25%, transparent);
    }
    :host(.dp-badge--danger) {
      --b-bg: var(--danger-soft);
      --b-fg: var(--danger);
      --b-border: color-mix(in srgb, var(--danger) 22%, transparent);
    }
    :host(.dp-badge--violet) {
      --b-bg: var(--violet-soft);
      --b-fg: var(--violet);
      --b-border: color-mix(in srgb, var(--violet) 22%, transparent);
    }
  `,
})
export class Badge {
  readonly tone = input<BadgeTone>('neutral');
  readonly icon = input<IconName | undefined>(undefined);
}

export type CefrLevel = 'A0' | 'A1' | 'A2' | 'B1' | 'B2';

/** Level emblem. Each level has a fixed hue progression (blue → violet → saffron) with subtle luxury sheen. */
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
      box-shadow:
        0 2px 8px -2px color-mix(in srgb, var(--lvl) 40%, transparent),
        inset 0 1px 0 rgb(255 255 255 / 0.28),
        inset 0 -2px 0 rgb(0 0 0 / 0.15);
      direction: ltr;
      user-select: none;
      transition: transform var(--dur-fast) var(--ease-spring);
    }
    :host:hover {
      transform: scale(1.06);
    }
    :host(.dp-level--sm) {
      width: 34px;
      height: 26px;
      font-size: 0.8125rem;
      border-radius: 8px;
    }
    :host(.dp-level--md) {
      width: 46px;
      height: 36px;
      font-size: 1rem;
    }
    :host(.dp-level--lg) {
      width: 66px;
      height: 52px;
      font-size: 1.375rem;
      border-radius: 14px;
    }
    :host(.dp-level--a0) {
      --lvl: linear-gradient(135deg, #6c7c9e, #4d5b78);
    }
    :host(.dp-level--a1) {
      --lvl: linear-gradient(135deg, #266cf0, #164fba);
    }
    :host(.dp-level--a2) {
      --lvl: linear-gradient(135deg, #4d5ef2, #303fb8);
    }
    :host(.dp-level--b1) {
      --lvl: linear-gradient(135deg, #7c4ee0, #5527b0);
    }
    :host(.dp-level--b2) {
      --lvl: linear-gradient(135deg, #e6991a, #a86b0a);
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
      padding: 2px 10px;
      border-radius: 6px;
      font-family: var(--font-display);
      font-style: normal;
      font-weight: 600;
      font-size: 0.9em;
      color: var(--g);
      background: color-mix(in srgb, var(--g) 12%, transparent);
      border-inline-start: 3px solid var(--g);
      box-shadow: 0 1px 2px rgb(0 0 0 / 0.04);
      transition: transform var(--dur-fast) var(--ease-spring);
    }
    :host:hover {
      transform: translateY(-1px);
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
