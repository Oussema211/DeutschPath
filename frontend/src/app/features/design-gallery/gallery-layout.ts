import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterOutlet } from '@angular/router';
import { I18nService, LOCALES, type Locale } from '../../core/i18n/i18n.service';
import { AppShell, type NavItem } from '../../design-system/app-shell/app-shell';

@Component({
  selector: 'dp-gallery-layout',
  imports: [AppShell, RouterOutlet, FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <dp-app-shell [navItems]="nav" homeRoute="/design">
      <label dpShellActions class="flex items-center gap-2 text-sm">
        <span class="dp-sr-only">{{ i18n.t('locale.label') }}</span>
        <select
          class="dp-select !min-h-[42px] !w-auto !rounded-full !py-0 ps-4 pe-8"
          [ngModel]="i18n.locale()"
          (ngModelChange)="setLocale($event)"
        >
          @for (l of locales; track l.code) {
            <option [value]="l.code">{{ l.label }}</option>
          }
        </select>
      </label>
      <p dpShellFooter class="m-0 px-3 text-xs dp-muted">
        Design system · v0.1<br />Internal reference
      </p>
      <router-outlet />
    </dp-app-shell>
  `,
})
export class GalleryLayout {
  protected readonly i18n = inject(I18nService);
  protected readonly locales = LOCALES;
  protected readonly nav: NavItem[] = [
    { route: '/design/foundations', labelKey: 'gallery.foundations', icon: 'layers' },
    { route: '/design/components', labelKey: 'gallery.components', icon: 'sparkles' },
    { route: '/design/patterns', labelKey: 'gallery.patterns', icon: 'map' },
  ];

  protected setLocale(code: Locale): void {
    this.i18n.setLocale(code);
  }
}
