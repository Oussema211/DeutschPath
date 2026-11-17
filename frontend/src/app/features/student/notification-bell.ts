import { CdkConnectedOverlay, CdkOverlayOrigin } from '@angular/cdk/overlay';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { NotificationApi } from '../../core/api/apis';
import type { NotificationItem } from '../../core/api/models';
import { I18nService } from '../../core/i18n/i18n.service';
import { Icon } from '../../design-system/icon/icon';
import { RelativeTimePipe } from '../../shared/formatting';

/** Bell with unread badge; opens a panel of real notifications (achievements, …). */
@Component({
  selector: 'dp-notification-bell',
  imports: [CdkConnectedOverlay, CdkOverlayOrigin, Icon, RelativeTimePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <button
      type="button"
      class="nb-btn"
      cdkOverlayOrigin
      #origin="cdkOverlayOrigin"
      (click)="toggle()"
      [attr.aria-expanded]="open()"
      aria-haspopup="dialog"
      [attr.aria-label]="i18n.t('common.notifications') + (unread() ? ' (' + unread() + ')' : '')"
    >
      <dp-icon name="bell" [size]="20" />
      @if (unread() > 0) {
        <span class="nb-badge" aria-hidden="true">{{ unread() > 9 ? '9+' : unread() }}</span>
      }
    </button>
    <ng-template
      cdkConnectedOverlay
      [cdkConnectedOverlayOrigin]="origin"
      [cdkConnectedOverlayOpen]="open()"
      [cdkConnectedOverlayHasBackdrop]="true"
      cdkConnectedOverlayBackdropClass="cdk-overlay-transparent-backdrop"
      [cdkConnectedOverlayPositions]="[
        { originX: 'end', originY: 'bottom', overlayX: 'end', overlayY: 'top', offsetY: 8 },
      ]"
      (backdropClick)="open.set(false)"
      (detach)="open.set(false)"
      (overlayKeydown)="$event.key === 'Escape' && open.set(false)"
    >
      <div
        class="nb-panel dp-enter-scale"
        role="dialog"
        [attr.aria-label]="i18n.t('common.notifications')"
      >
        <div class="nb-head">
          <strong>{{ i18n.t('common.notifications') }}</strong>
          @if (unread() > 0) {
            <button type="button" class="nb-link" (click)="readAll()">
              {{ i18n.t('notif.readAll') }}
            </button>
          }
        </div>
        @if (items().length === 0) {
          <p class="nb-empty">{{ i18n.t('notif.empty') }}</p>
        } @else {
          <ul class="nb-list">
            @for (n of items(); track n.id) {
              <li>
                <button
                  type="button"
                  class="nb-item"
                  [class.nb-item--unread]="!n.read"
                  (click)="openItem(n)"
                >
                  <span class="nb-dot" aria-hidden="true"></span>
                  <span class="nb-text">
                    <strong>{{ n.title }}</strong>
                    @if (n.body) {
                      <span>{{ n.body }}</span>
                    }
                    <small>{{ n.createdAt | relativeTime }}</small>
                  </span>
                </button>
              </li>
            }
          </ul>
        }
      </div>
    </ng-template>
  `,
  styles: `
    .nb-btn {
      position: relative;
      display: grid;
      place-items: center;
      width: 42px;
      height: 42px;
      border: 1px solid var(--line);
      border-radius: 50%;
      background: var(--surface);
      color: var(--ink);
      cursor: pointer;
    }
    .nb-btn:focus-visible {
      outline: none;
      box-shadow: var(--focus-ring);
    }
    .nb-badge {
      position: absolute;
      top: -3px;
      inset-inline-end: -3px;
      min-width: 18px;
      height: 18px;
      padding: 0 4px;
      border-radius: 9px;
      background: var(--terracotta);
      color: #fff;
      font-size: 11px;
      font-weight: 700;
      line-height: 18px;
      text-align: center;
    }
    .nb-panel {
      width: min(360px, calc(100vw - 32px));
      max-height: 70vh;
      overflow: auto;
      border-radius: var(--radius-lg);
      border: 1px solid var(--line);
      background: var(--surface);
      box-shadow: var(--shadow-3);
    }
    .nb-head {
      display: flex;
      justify-content: space-between;
      align-items: center;
      padding: 14px 16px;
      border-bottom: 1px solid var(--line);
    }
    .nb-link {
      border: none;
      background: none;
      color: var(--primary);
      font: inherit;
      font-size: var(--text-small);
      font-weight: 600;
      cursor: pointer;
    }
    .nb-empty {
      margin: 0;
      padding: 24px 16px;
      color: var(--muted);
      text-align: center;
    }
    .nb-list {
      list-style: none;
      margin: 0;
      padding: 6px;
    }
    .nb-item {
      display: flex;
      gap: 10px;
      width: 100%;
      padding: 10px;
      border: none;
      border-radius: var(--radius-md);
      background: none;
      color: inherit;
      font: inherit;
      text-align: start;
      cursor: pointer;
    }
    .nb-item:hover {
      background: var(--surface-2);
    }
    .nb-dot {
      width: 8px;
      height: 8px;
      margin-top: 7px;
      border-radius: 50%;
      flex-shrink: 0;
      background: transparent;
    }
    .nb-item--unread .nb-dot {
      background: var(--primary);
    }
    .nb-text {
      display: grid;
      gap: 2px;
      font-size: var(--text-small);
    }
    .nb-text span {
      color: var(--ink-soft);
    }
    .nb-text small {
      color: var(--muted);
    }
  `,
})
export class NotificationBell {
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(NotificationApi);
  private readonly router = inject(Router);

  protected readonly open = signal(false);
  protected readonly items = signal<NotificationItem[]>([]);
  protected readonly unread = signal(0);

  constructor() {
    this.load();
    // Refresh the badge periodically while the app is open (cheap, user-scoped endpoint).
    const timer = setInterval(() => this.load(), 120_000);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
  }

  protected toggle(): void {
    this.open.update((o) => !o);
    if (this.open()) this.load();
  }

  protected openItem(n: NotificationItem): void {
    if (!n.read) this.api.read(n.id).subscribe(() => this.load());
    this.open.set(false);
    if (n.link && n.link.startsWith('/')) void this.router.navigateByUrl(n.link);
  }

  protected readAll(): void {
    this.api.readAll().subscribe(() => this.load());
  }

  private load(): void {
    this.api.list().subscribe({
      next: (res) => {
        this.items.set(res.items);
        this.unread.set(res.unread);
      },
      error: () => {
        /* badge stays as is; the page itself surfaces connectivity errors */
      },
    });
  }
}
