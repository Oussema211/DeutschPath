import { ChangeDetectionStrategy, Component, Injectable, inject, signal } from '@angular/core';
import { I18nService } from '../../core/i18n/i18n.service';
import { Icon } from '../icon/icon';
import type { IconName } from '../icon/icon.registry';

export type ToastTone = 'info' | 'success' | 'error';

export interface Toast {
  id: number;
  tone: ToastTone;
  message: string;
}

const ICON: Record<ToastTone, IconName> = {
  info: 'info',
  success: 'circle-check',
  error: 'triangle-alert',
};

/** App-wide notifications. Errors stay longer and are announced assertively. */
@Injectable({ providedIn: 'root' })
export class ToastService {
  private seq = 0;
  readonly toasts = signal<readonly Toast[]>([]);

  show(
    message: string,
    tone: ToastTone = 'info',
    durationMs = tone === 'error' ? 7000 : 4000,
  ): number {
    const id = ++this.seq;
    this.toasts.update((list) => [...list.slice(-2), { id, tone, message }]);
    if (durationMs > 0) setTimeout(() => this.dismiss(id), durationMs);
    return id;
  }
  success(message: string): number {
    return this.show(message, 'success');
  }
  error(message: string): number {
    return this.show(message, 'error');
  }
  dismiss(id: number): void {
    this.toasts.update((list) => list.filter((t) => t.id !== id));
  }
}

@Component({
  selector: 'dp-toast-outlet',
  imports: [Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="dp-toasts" aria-live="polite" aria-relevant="additions">
      @for (toast of service.toasts(); track toast.id) {
        <div
          class="dp-toast dp-toast--{{ toast.tone }}"
          [attr.role]="toast.tone === 'error' ? 'alert' : 'status'"
          animate.enter="dp-enter-scale"
          animate.leave="dp-leave"
        >
          <dp-icon [name]="icon[toast.tone]" [size]="20" />
          <p>{{ toast.message }}</p>
          <button type="button" class="dp-toast__close" (click)="service.dismiss(toast.id)">
            <dp-icon name="x" [size]="16" [label]="i18n.t('common.close')" />
          </button>
        </div>
      }
    </div>
  `,
  styles: `
    .dp-toasts {
      position: fixed;
      z-index: 1000;
      inset-inline: 16px;
      bottom: calc(var(--bottomnav-h) + 16px + env(safe-area-inset-bottom));
      display: flex;
      flex-direction: column;
      align-items: center;
      gap: 8px;
      pointer-events: none;
    }
    @media (min-width: 64rem) {
      .dp-toasts {
        inset-inline: auto 24px;
        bottom: 24px;
        align-items: flex-end;
      }
    }
    .dp-toast {
      pointer-events: auto;
      display: flex;
      align-items: center;
      gap: 12px;
      width: min(420px, 100%);
      box-sizing: border-box;
      padding: 12px 8px 12px 16px;
      border-radius: var(--radius-md);
      background: var(--ink);
      color: var(--paper);
      box-shadow: var(--shadow-3);
    }
    .dp-toast p {
      flex: 1;
      margin: 0;
      font-size: var(--text-small);
      font-weight: 500;
    }
    .dp-toast--success dp-icon:first-child {
      color: var(--olive-soft);
    }
    .dp-toast--error {
      background: var(--danger);
      color: #fff;
    }
    .dp-toast__close {
      display: grid;
      place-items: center;
      width: 32px;
      height: 32px;
      border: none;
      border-radius: 50%;
      background: transparent;
      color: inherit;
      cursor: pointer;
      opacity: 0.8;
    }
    .dp-toast__close:hover {
      opacity: 1;
      background: rgb(255 255 255 / 0.12);
    }
  `,
})
export class ToastOutlet {
  protected readonly service = inject(ToastService);
  protected readonly i18n = inject(I18nService);
  protected readonly icon = ICON;
}
