import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { I18nService } from './core/i18n/i18n.service';
import { InstallService } from './core/pwa/install.service';
import { ThemeService } from './core/theme/theme.service';
import { ToastOutlet } from './design-system/toast/toast';

@Component({
  selector: 'dp-root',
  imports: [RouterOutlet, ToastOutlet],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <router-outlet />
    <dp-toast-outlet />
  `,
})
export class App {
  constructor() {
    // Eagerly create global services so <html> theme/lang/dir are kept in sync from boot.
    inject(ThemeService);
    inject(I18nService);
    // The browser announces that the app can be installed only once, early.
    inject(InstallService);
  }
}
