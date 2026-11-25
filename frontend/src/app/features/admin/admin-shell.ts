import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterLink, RouterOutlet } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { I18nService } from '../../core/i18n/i18n.service';
import { AppShell, type NavItem } from '../../design-system/app-shell/app-shell';
import { Badge } from '../../design-system/badge/badge';
import { Icon } from '../../design-system/icon/icon';

/** Staff area frame. Access is guarded in the router AND enforced by the API (roles). */
@Component({
  selector: 'dp-admin-shell',
  imports: [AppShell, RouterOutlet, RouterLink, Badge, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <dp-app-shell [navItems]="nav" homeRoute="/admin">
      <ng-container dpShellActions>
        <dp-badge tone="violet" icon="settings">{{ i18n.t('admin.badge') }}</dp-badge>
      </ng-container>
      <div dpShellFooter class="as-footer">
        <a routerLink="/app" class="as-row"
          ><dp-icon name="arrow-left" [size]="18" />{{ i18n.t('admin.backToApp') }}</a
        >
        <button type="button" class="as-row" (click)="logout()">
          <dp-icon name="log-out" [size]="18" />{{ i18n.t('auth.logout') }}
        </button>
      </div>
      <router-outlet />
    </dp-app-shell>
  `,
  styles: `
    .as-footer {
      display: grid;
      gap: 4px;
    }
    .as-row {
      display: flex;
      align-items: center;
      gap: 10px;
      min-height: 44px;
      padding: 0 12px;
      border: none;
      border-radius: var(--radius-md);
      background: none;
      color: var(--sb-muted, var(--muted));
      font: inherit;
      font-weight: 600;
      text-decoration: none;
      cursor: pointer;
    }
    .as-row:hover {
      background: var(--sb-hover, var(--surface-2));
      color: var(--logo-word, var(--ink));
    }
  `,
})
export class AdminShell {
  protected readonly i18n = inject(I18nService);
  private readonly auth = inject(AuthService);
  protected readonly nav: NavItem[] = [
    { route: '/admin', labelKey: 'admin.nav.students', icon: 'users', exact: true },
    { route: '/admin/curriculum', labelKey: 'admin.nav.curriculum', icon: 'layers' },
    { route: '/admin/payments', labelKey: 'admin.nav.payments', icon: 'key' },
    { route: '/admin/ai', labelKey: 'admin.nav.ai', icon: 'sparkles' },
    { route: '/app', labelKey: 'admin.nav.studentApp', icon: 'graduation-cap', exact: true },
  ];

  protected logout(): void {
    this.auth.logout().subscribe();
  }
}
