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
          <dp-icon [name]="icon[toast.tone]" [size]="20" class="dp-toast__icon" />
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
      gap: 10px;
      pointer-events: none;
    }
    @media (min-width: 64rem) {
      .dp-toasts {
        inset-inline: auto 28px;
        bottom: 28px;
        align-items: flex-end;
      }
    }
    .dp-toast {
      pointer-events: auto;
      display: flex;
      align-items: center;
      gap: 14px;
      width: min(440px, 100%);
      box-sizing: border-box;
      padding: 14px 10px 14px 18px;
      border-radius: var(--radius-lg);
      background: color-mix(in srgb, var(--ink) 92%, #040816);
      color: var(--paper);
      box-shadow: var(--shadow-3), 0 8px 32px -8px rgb(0 0 0 / 0.5);
      border: 1px solid rgb(255 255 255 / 0.1);
      backdrop-filter: blur(12px);
      -webkit-backdrop-filter: blur(12px);
    }
    .dp-toast p {
      flex: 1;
      margin: 0;
      font-size: var(--text-small);
      font-weight: 550;
      line-height: 1.4;
    }
    .dp-toast__icon {
      flex-shrink: 0;
    }
    .dp-toast--info .dp-toast__icon {
      color: var(--primary);
    }
    .dp-toast--success {
      border-color: color-mix(in srgb, var(--olive) 40%, transparent);
    }
    .dp-toast--success .dp-toast__icon {
      color: var(--olive);
    }
    .dp-toast--error {
      background: color-mix(in srgb, var(--danger) 90%, #1a0406);
      color: #fff;
      border-color: color-mix(in srgb, var(--danger) 50%, transparent);
      box-shadow: 0 12px 36px -8px color-mix(in srgb, var(--danger) 40%, transparent);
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
      opacity: 0.75;
      transition:
        opacity var(--dur-fast),
        background-color var(--dur-fast),
        transform var(--dur-fast) var(--ease-spring);
    }
    .dp-toast__close:hover {
      opacity: 1;
      background: rgb(255 255 255 / 0.15);
      transform: scale(1.1);
    }
  `,
})
export class ToastOutlet {
  protected readonly service = inject(ToastService);
  protected readonly i18n = inject(I18nService);
  protected readonly icon = ICON;
}
