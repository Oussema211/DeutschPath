import { Injectable, signal } from '@angular/core';
import { environment } from '../../../environments/environment';

interface InstallPromptEvent extends Event {
  prompt(): Promise<void>;
  userChoice: Promise<{ outcome: 'accepted' | 'dismissed' }>;
}

/** Service worker registration and "install the app" support. Created at startup (see App). */
@Injectable({ providedIn: 'root' })
export class InstallService {
  private event: InstallPromptEvent | null = null;
  /** The browser offers an install dialog. */
  readonly canPrompt = signal(false);
  readonly installed = signal(globalThis.matchMedia?.('(display-mode: standalone)').matches ?? false);
  /** iPhone/iPad have no install dialog: the student adds the app from the Share menu. */
  readonly needsShareMenu = /iPhone|iPad|iPod/.test(globalThis.navigator?.userAgent ?? '');

  constructor() {
    if (environment.production && 'serviceWorker' in navigator) {
      navigator.serviceWorker.register('/sw.js').catch(() => undefined); // optional: the site works without it
    }
    globalThis.addEventListener('beforeinstallprompt', (e) => {
      e.preventDefault();
      this.event = e as InstallPromptEvent;
      this.canPrompt.set(true);
    });
    globalThis.addEventListener('appinstalled', () => {
      this.installed.set(true);
      this.canPrompt.set(false);
    });
  }

  async install(): Promise<void> {
    const e = this.event;
    if (!e) return;
    // A prompt event works once.
    this.event = null;
    this.canPrompt.set(false);
    await e.prompt();
    await e.userChoice;
  }
}
