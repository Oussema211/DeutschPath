import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { RouterLink, RouterOutlet } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { BillingApi, formatTnd, type BillingStatus } from '../../core/api/billing-api';
import { I18nService } from '../../core/i18n/i18n.service';
import { StudyTimer } from '../../core/study/study-timer';
import { AppShell, type NavItem } from '../../design-system/app-shell/app-shell';
import { Avatar } from '../../design-system/avatar/avatar';
import { Icon } from '../../design-system/icon/icon';
import { ToastService } from '../../design-system/toast/toast';
import { BestScores } from '../games/game-kit';
import { QuickSearch } from '../search/quick-search';
import { NotificationBell } from './notification-bell';

export const STUDENT_NAV: NavItem[] = [
  { route: '/app', labelKey: 'nav.today', icon: 'home', exact: true },
  { route: '/app/path', labelKey: 'nav.path', icon: 'map' },
  { route: '/app/practice', labelKey: 'nav.practice', icon: 'dumbbell' },
  { route: '/app/games', labelKey: 'nav.games', icon: 'gamepad' },
  { route: '/app/progress', labelKey: 'nav.progress', icon: 'bar-chart' },
  { route: '/app/tutor', labelKey: 'nav.tutor', icon: 'bot' },
];

@Component({
  selector: 'dp-student-shell',
  imports: [AppShell, RouterOutlet, RouterLink, Avatar, Icon, NotificationBell, QuickSearch],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <dp-app-shell [navItems]="nav()" homeRoute="/app">
      <ng-container dpShellActions>
        <dp-quick-search />
        <a routerLink="/app/games" class="ss-arcade-chip" [attr.aria-label]="i18n.t('nav.games')">
          <span class="ss-arcade-chip__star">⭐</span>
          <span class="ss-arcade-chip__score">{{ arcadeTotal() }}</span>
          <span class="ss-arcade-chip__label">PTS</span>
        </a>
        <dp-notification-bell />
        <a routerLink="/app/profile" class="ss-avatar" [attr.aria-label]="i18n.t('nav.profile')">
          <dp-avatar [name]="auth.user()?.displayName ?? '?'" [size]="40" />
        </a>
      </ng-container>
      <div dpShellFooter class="ss-footer">
        <a routerLink="/app/library" class="ss-row"><dp-icon name="library" [size]="18" />{{ i18n.t('nav.library') }}</a>
        <a routerLink="/app/subscription" class="ss-row"><dp-icon name="key" [size]="18" />{{ i18n.t('nav.subscription') }}</a>
        <a routerLink="/app/certificates" class="ss-row"><dp-icon name="trophy" [size]="18" />{{ i18n.t('nav.certificates') }}</a>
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
      @if (trialBanner(); as b) {
        <div
          class="ss-trial"
          [class.ss-trial--calm]="b.state === 'TRIAL' && b.daysLeft > 3"
          [class.ss-trial--expired]="b.state === 'EXPIRED'"
          role="status"
        >
          <dp-icon [name]="b.state === 'EXPIRED' ? 'lock' : 'clock'" [size]="18" />
          <span class="ss-verify__text">
            @if (b.state === 'EXPIRED') {
              {{ i18n.t('billing.banner.expired') }}
            } @else if (b.daysLeft > 3) {
              {{ i18n.t('billing.banner.trialCalm', { n: b.daysLeft, price: price(b.priceMillimes) }) }}
            } @else {
              {{ i18n.t('billing.banner.trial', { n: b.daysLeft }) }}
            }
          </span>
          <a routerLink="/app/subscription" class="ss-verify__btn">{{ i18n.t('billing.banner.cta') }}</a>
        </div>
      }
      @if (showVerify()) {
        <div class="ss-verify" role="status">
          <dp-icon name="mail" [size]="18" />
          <span class="ss-verify__text">{{ i18n.t('verify.banner') }}</span>
          <span class="ss-verify__actions">
            <a routerLink="/confirm-email" class="ss-verify__btn">{{ i18n.t('verify.enterCode') }}</a>
            <button type="button" class="ss-verify__btn" [disabled]="resending()" (click)="resend()">
              {{ i18n.t('verify.resend') }}
            </button>
            <button type="button" class="ss-verify__close" (click)="dismissed.set(true)" [attr.aria-label]="i18n.t('common.close')">
              <dp-icon name="x" [size]="16" />
            </button>
          </span>
        </div>
      }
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
    .ss-arcade-chip {
      display: inline-flex;
      align-items: center;
      gap: 6px;
      height: 38px;
      padding: 0 12px;
      border-radius: var(--radius-full);
      background: linear-gradient(135deg, rgba(245, 158, 11, 0.14), rgba(236, 72, 153, 0.08));
      border: 1px solid rgba(245, 158, 11, 0.4);
      color: var(--ink);
      text-decoration: none;
      font-size: 0.8125rem;
      font-weight: 750;
      letter-spacing: 0.02em;
      transition:
        transform var(--dur-fast) var(--ease-spring),
        box-shadow var(--dur-fast) var(--ease-luxury),
        border-color var(--dur-fast) var(--ease-out);
    }
    /* Phones: the games tab is one tap away, keep the top bar uncluttered. */
    @media (max-width: 40rem) {
      .ss-arcade-chip {
        display: none;
      }
    }
    .ss-arcade-chip:hover {
      transform: scale(1.05);
      border-color: #f59e0b;
      box-shadow: 0 4px 16px -2px rgba(245, 158, 11, 0.45);
    }
    .ss-arcade-chip__star {
      font-size: 0.9375rem;
      filter: drop-shadow(0 2px 4px rgba(245, 158, 11, 0.5));
    }
    .ss-arcade-chip__score {
      font-weight: 850;
      color: #d97706;
    }
    :host-context([data-theme='dark']) .ss-arcade-chip__score {
      color: #fcd34d;
    }
    .ss-arcade-chip__label {
      font-size: 0.6875rem;
      color: var(--muted);
      font-weight: 700;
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
      color: var(--sb-muted, var(--muted));
      font: inherit;
      font-weight: 600;
      text-decoration: none;
      text-align: start;
      cursor: pointer;
    }
    .ss-row:hover {
      background: var(--sb-hover, var(--surface-2));
      color: var(--logo-word, var(--ink));
    }
    /* Banners line up with the page content (.dp-container gutters). */
    @media (min-width: 48rem) {
      .ss-verify,
      .ss-trial {
        --ss-gutter: 40px;
      }
    }
    .ss-verify {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 10px 12px;
      margin: 16px var(--ss-gutter, 20px);
      padding: 12px 16px;
      border-radius: var(--radius-md);
      background: var(--accent-soft);
      color: var(--ink);
      font-size: var(--text-small);
      border: 1px solid color-mix(in srgb, var(--accent) 35%, transparent);
    }
    .ss-verify__text {
      flex: 1 1 16rem;
    }
    .ss-verify__actions {
      display: flex;
      align-items: center;
      gap: 6px;
    }
    .ss-verify__btn {
      min-height: 36px;
      padding: 0 12px;
      border: none;
      border-radius: var(--radius-sm);
      background: transparent;
      color: var(--primary);
      font: inherit;
      font-weight: 700;
      text-decoration: none;
      cursor: pointer;
      display: inline-flex;
      align-items: center;
    }
    .ss-verify__btn:hover {
      background: color-mix(in srgb, var(--primary) 8%, transparent);
    }
    .ss-verify__close {
      display: grid;
      place-items: center;
      width: 36px;
      height: 36px;
      border: none;
      border-radius: var(--radius-sm);
      background: transparent;
      color: var(--muted);
      cursor: pointer;
    }
    .ss-trial {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 10px 12px;
      margin: 16px var(--ss-gutter, 20px);
      padding: 12px 16px;
      border-radius: var(--radius-md);
      background: var(--primary-soft);
      color: var(--ink);
      font-size: var(--text-small);
      border: 1px solid color-mix(in srgb, var(--primary) 30%, transparent);
    }
    .ss-trial--calm {
      background: var(--surface-2);
      border-color: var(--line);
    }
    .ss-trial--expired {
      background: var(--danger-soft);
      border-color: color-mix(in srgb, var(--danger) 35%, transparent);
    }
    .ss-name {
      color: var(--logo-word, var(--ink));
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
  private readonly toast = inject(ToastService);
  private readonly billing = signal<BillingStatus | null>(null);
  protected readonly bestScores = inject(BestScores);
  protected readonly arcadeTotal = computed(() => this.bestScores.total());

  /**
   * Shown for the whole trial (so new students know it ends and what it costs), more urgent in
   * the last 3 days, and once access has expired.
   */
  protected readonly trialBanner = computed(() => {
    const b = this.billing();
    if (!b) return null;
    if (b.state === 'EXPIRED') return b;
    if (b.state === 'TRIAL' && !b.pending) return b;
    return null;
  });
  protected readonly price = formatTnd;

  constructor() {
    const studyTimer = inject(StudyTimer);
    studyTimer.start();
    inject(DestroyRef).onDestroy(() => studyTimer.stop());
    inject(BillingApi).status().subscribe({ next: (b) => this.billing.set(b), error: () => undefined });
  }

  protected readonly dismissed = signal(false);
  protected readonly resending = signal(false);
  protected readonly showVerify = computed(() => {
    const u = this.auth.user();
    return !!u && !u.emailVerified && !this.dismissed();
  });

  protected resend(): void {
    const email = this.auth.user()?.email;
    if (!email || this.resending()) return;
    this.resending.set(true);
    this.auth.resendConfirmation(email).subscribe({
      next: () => {
        this.resending.set(false);
        this.toast.success(this.i18n.t('verify.sent'));
      },
      error: () => {
        this.resending.set(false);
        this.toast.error(this.i18n.t('error.genericBody'));
      },
    });
  }

  protected logout(): void {
    this.auth.logout().subscribe();
  }
}
