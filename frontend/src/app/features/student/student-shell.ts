import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterLink, RouterOutlet } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { I18nService } from '../../core/i18n/i18n.service';
import { AppShell, type NavItem } from '../../design-system/app-shell/app-shell';
import { Avatar } from '../../design-system/avatar/avatar';
import { Icon } from '../../design-system/icon/icon';
import { NotificationBell } from './notification-bell';

export const STUDENT_NAV: NavItem[] = [
  { route: '/app', labelKey: 'nav.today', icon: 'home', exact: true },
  { route: '/app/path', labelKey: 'nav.path', icon: 'map' },
  { route: '/app/revision', labelKey: 'nav.revision', icon: 'rotate-ccw' },
  { route: '/app/progress', labelKey: 'nav.progress', icon: 'bar-chart' },
  { route: '/app/tutor', labelKey: 'nav.tutor', icon: 'bot' },
];

@Component({
  selector: 'dp-student-shell',
  imports: [AppShell, RouterOutlet, RouterLink, Avatar, Icon, NotificationBell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <dp-app-shell [navItems]="nav()" homeRoute="/app">
      <ng-container dpShellActions>
        <dp-notification-bell />
        <a routerLink="/app/profile" class="ss-avatar" [attr.aria-label]="i18n.t('nav.profile')">
          <dp-avatar [name]="auth.user()?.displayName ?? '?'" [size]="40" />
        </a>
      </ng-container>
      <div dpShellFooter class="ss-footer">
        @if (isStaff()) {
          <a routerLink="/admin" class="ss-row"
            ><dp-icon name="settings" [size]="18" />{{ i18n.t('nav.admin') }}</a
          >
        }
        <a routerLink="/app/profile" class="ss-row">
          <dp-avatar [name]="auth.user()?.displayName ?? '?'" [size]="32" />
          <span class="ss-name">{{ auth.user()?.displayName }}</span>
        </a>
        <button type="button" class="ss-row" (click)="logout()">
          <dp-icon name="log-out" [size]="18" />{{ i18n.t('auth.logout') }}
        </button>
      </div>
      <router-outlet />
    </dp-app-shell>
  `,
  styles: `
    .ss-avatar {
      display: inline-flex;
      border-radius: 50%;
    }
    .ss-avatar:focus-visible {
      outline: none;
      box-shadow: var(--focus-ring);
    }
    @media (min-width: 64rem) {
      .ss-avatar {
        display: none;
      }
    }
    .ss-footer {
      display: grid;
      gap: 4px;
    }
    .ss-row {
      display: flex;
      align-items: center;
      gap: 10px;
      min-height: 44px;
      padding: 0 12px;
      border: none;
      border-radius: var(--radius-md);
      background: none;
      color: var(--muted);
      font: inherit;
      font-weight: 600;
      text-decoration: none;
      text-align: start;
      cursor: pointer;
    }
    .ss-row:hover {
      background: var(--surface-2);
      color: var(--ink);
    }
    .ss-name {
      color: var(--ink);
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }
  `,
})
export class StudentShell {
  protected readonly auth = inject(AuthService);
  protected readonly i18n = inject(I18nService);
  protected readonly nav = computed(() => STUDENT_NAV);
  protected readonly isStaff = computed(() => this.auth.hasRole('ADMIN', 'TEACHER'));

  protected logout(): void {
    this.auth.logout().subscribe();
  }
}
