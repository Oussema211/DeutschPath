import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { I18nService } from '../../core/i18n/i18n.service';
import type { MessageKey } from '../../core/i18n/messages.fr';
import { ThemeService } from '../../core/theme/theme.service';
import { Logo } from '../brand/logo';
import { Icon } from '../icon/icon';
import type { IconName } from '../icon/icon.registry';

export interface NavItem {
  route: string;
  labelKey: MessageKey;
  icon: IconName;
  /** Match the route exactly (use for index routes like /app). */
  exact?: boolean;
}

/**
 * Responsive application frame.
 *  - ≥ 1024px: fixed sidebar (logo, primary nav, footer slot) + top bar.
 *  - < 1024px: compact top bar + bottom tab bar (max 5 items).
 * Page content is projected; top-bar actions go in [dpShellActions], sidebar footer in [dpShellFooter].
 */
@Component({
  selector: 'dp-app-shell',
  imports: [RouterLink, RouterLinkActive, Logo, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './app-shell.html',
  styleUrl: './app-shell.css',
})
export class AppShell {
  readonly navItems = input.required<readonly NavItem[]>();
  readonly homeRoute = input<string>('/');

  protected readonly i18n = inject(I18nService);
  protected readonly theme = inject(ThemeService);
  protected readonly themeIcon = computed<IconName>(() =>
    this.theme.resolved() === 'dark' ? 'sun' : 'moon',
  );
}
