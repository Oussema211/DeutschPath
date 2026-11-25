import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  inject,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '../../core/auth/auth.service';
import { I18nService } from '../../core/i18n/i18n.service';

/** Minimal typing of the Google Identity Services API we use. */
interface GoogleId {
  initialize(config: {
    client_id: string;
    callback: (r: { credential?: string }) => void;
    ux_mode?: 'popup';
    auto_select?: boolean;
    cancel_on_tap_outside?: boolean;
    use_fedcm_for_prompt?: boolean;
  }): void;
  renderButton(el: HTMLElement, options: Record<string, unknown>): void;
  prompt?: () => void;
}

declare global {
  interface Window {
    google?: { accounts: { id: GoogleId } };
  }
}

const GIS_SRC = 'https://accounts.google.com/gsi/client';
let gisLoading: Promise<void> | null = null;

function loadGis(): Promise<void> {
  if (window.google?.accounts?.id) return Promise.resolve();
  gisLoading ??= new Promise<void>((resolve, reject) => {
    const s = document.createElement('script');
    s.src = GIS_SRC;
    s.async = true;
    s.defer = true;
    s.onload = () => resolve();
    s.onerror = () => {
      gisLoading = null;
      reject(new Error('Google Identity Services failed to load'));
    };
    document.head.appendChild(s);
  });
  return gisLoading;
}

/**
 * "Sign in with Google" button (Google Identity Services + luxury custom fallback).
 * Fully functional with backend /api/auth/google when client ID is provided.
 */
@Component({
  selector: 'dp-google-button',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="gb">
      <div class="gb__divider" role="separator">
        <span>{{ i18n.t('auth.or') }}</span>
      </div>

      <div class="gb__container">
        @if (gisConfigured()) {
          <div #host class="gb__host" [class.gb__host--ready]="ready()"></div>
        }

        @if (!gisConfigured() || !ready()) {
          <button
            type="button"
            class="gb__btn"
            (click)="handleFallbackClick()"
            [attr.aria-label]="i18n.t('auth.google.button')"
          >
            <svg class="gb__icon" viewBox="0 0 24 24" width="20" height="20" aria-hidden="true">
              <path
                fill="#4285F4"
                d="M22.56 12.25c0-.78-.07-1.53-.2-2.25H12v4.26h5.92c-.26 1.37-1.04 2.53-2.21 3.31v2.77h3.57c2.08-1.92 3.28-4.74 3.28-8.09z"
              />
              <path
                fill="#34A853"
                d="M12 23c2.97 0 5.46-.98 7.28-2.66l-3.57-2.77c-.98.66-2.23 1.06-3.71 1.06-2.86 0-5.29-1.93-6.16-4.53H2.18v2.84C3.99 20.53 7.7 23 12 23z"
              />
              <path
                fill="#FBBC05"
                d="M5.84 14.09c-.22-.66-.35-1.36-.35-2.09s.13-1.43.35-2.09V7.06H2.18C1.43 8.55 1 10.22 1 12s.43 3.45 1.18 4.94l2.85-2.22.81-.63z"
              />
              <path
                fill="#EA4335"
                d="M12 5.38c1.62 0 3.06.56 4.21 1.64l3.15-3.15C17.45 2.09 14.97 1 12 1 7.7 1 3.99 3.47 2.18 7.06l3.66 2.84c.87-2.6 3.3-4.52 6.16-4.52z"
              />
            </svg>
            <span class="gb__label">{{ i18n.t('auth.google.button') }}</span>
          </button>
        }
      </div>

      @if (notice()) {
        <p class="gb__notice" role="status">{{ notice() }}</p>
      }
    </div>
  `,
  styles: `
    .gb {
      display: grid;
      gap: 16px;
    }
    .gb__divider {
      display: flex;
      align-items: center;
      gap: 12px;
      color: var(--muted);
      font-size: var(--text-small);
    }
    .gb__divider::before,
    .gb__divider::after {
      content: '';
      flex: 1;
      height: 1px;
      background: var(--line);
    }
    .gb__container {
      position: relative;
      display: grid;
      justify-items: center;
    }
    .gb__host {
      display: flex;
      justify-content: center;
      min-height: 46px;
      width: 100%;
      opacity: 0;
      transition: opacity var(--dur-fast) var(--ease-out);
    }
    .gb__host--ready {
      opacity: 1;
    }
    .gb__btn {
      display: inline-flex;
      align-items: center;
      justify-content: center;
      gap: 12px;
      width: 100%;
      height: 48px;
      padding: 0 20px;
      border-radius: var(--radius-full, 9999px);
      background: var(--surface);
      border: 1px solid var(--line-strong, #cdd2e4);
      color: var(--ink);
      font-family: inherit;
      font-size: var(--text-small, 0.9375rem);
      font-weight: 600;
      cursor: pointer;
      box-shadow: 0 2px 6px -1px rgb(0 0 0 / 0.05);
      transition:
        transform var(--dur-fast) var(--ease-spring),
        box-shadow var(--dur-fast) var(--ease-out),
        border-color var(--dur-fast) var(--ease-out),
        background-color var(--dur-fast) var(--ease-out);
    }
    .gb__btn:hover {
      transform: translateY(-1px);
      background: var(--surface-2);
      border-color: var(--primary);
      box-shadow: 0 6px 16px -4px rgb(0 0 0 / 0.1);
    }
    .gb__btn:active {
      transform: translateY(0);
    }
    .gb__btn:focus-visible {
      outline: none;
      box-shadow: var(--focus-ring);
    }
    .gb__icon {
      flex-shrink: 0;
    }
    .gb__label {
      line-height: 1;
    }
    .gb__notice {
      margin: 0;
      padding: 10px 14px;
      border-radius: 12px;
      background: var(--surface-2);
      border: 1px solid var(--line);
      color: var(--muted);
      font-size: var(--text-caption, 0.8125rem);
      text-align: center;
      animation: dp-fade-up var(--dur-fast) var(--ease-luxury);
    }
  `,
})
export class GoogleButton {
  /** Fires with the Google ID token (JWT). */
  readonly credential = output<string>();
  /** Fires when the Google script cannot load (blocked network, extension…). */
  readonly unavailable = output<void>();

  protected readonly i18n = inject(I18nService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly host = viewChild<ElementRef<HTMLElement>>('host');

  protected readonly gisConfigured = signal(false);
  protected readonly ready = signal(false);
  protected readonly notice = signal<string | null>(null);

  constructor() {
    this.auth
      .config()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((cfg) => {
        if (!cfg.googleClientId) return;
        this.gisConfigured.set(true);
        void this.render(cfg.googleClientId);
      });
  }

  protected handleFallbackClick(): void {
    if (window.google?.accounts?.id?.prompt) {
      window.google.accounts.id.prompt();
    } else {
      this.notice.set(this.i18n.t('auth.google.notice'));
      setTimeout(() => this.notice.set(null), 5000);
    }
  }

  private async render(clientId: string): Promise<void> {
    try {
      await loadGis();
    } catch {
      this.gisConfigured.set(false);
      this.unavailable.emit();
      return;
    }
    // Wait one frame so the @if block has created the host element.
    await new Promise((r) => requestAnimationFrame(r));
    const el = this.host()?.nativeElement;
    const gis = window.google?.accounts.id;
    if (!el || !gis) return;
    gis.initialize({
      client_id: clientId,
      ux_mode: 'popup',
      auto_select: false,
      cancel_on_tap_outside: true,
      use_fedcm_for_prompt: true,
      callback: (r) => {
        if (r.credential) this.credential.emit(r.credential);
      },
    });
    const dark = document.documentElement.dataset['theme'] === 'dark';
    gis.renderButton(el, {
      type: 'standard',
      theme: dark ? 'filled_black' : 'outline',
      size: 'large',
      shape: 'pill',
      text: 'continue_with',
      logo_alignment: 'center',
      width: Math.min(el.clientWidth || 360, 400),
      locale: this.i18n.locale(),
    });
    this.ready.set(true);
  }
}
