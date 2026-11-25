import { HttpClient } from '@angular/common/http';
import { DOCUMENT } from '@angular/common';
import { Injectable, inject } from '@angular/core';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthService } from '../auth/auth.service';
import { I18nService, type Locale } from './i18n.service';

/**
 * The one way to change language. The choice is saved on the account, so the whole experience
 * (interface, lessons, exercises, AI teacher, emails) stays in that language on every device until
 * the student changes it again. Inside the app the current page is reloaded so content that was
 * already fetched comes back in the new language.
 */
@Injectable({ providedIn: 'root' })
export class LanguageService {
  private readonly i18n = inject(I18nService);
  private readonly auth = inject(AuthService);
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly doc = inject(DOCUMENT);

  async change(locale: Locale): Promise<void> {
    if (locale === this.i18n.locale()) return;
    this.i18n.setLocale(locale);
    if (!this.auth.isAuthenticated()) return;
    this.auth.patchUser({ uiLocale: locale });
    try {
      await firstValueFrom(
        this.http.put(`${environment.apiBaseUrl}/student/profile/locale`, { uiLocale: locale }),
      );
    } catch {
      // Staff accounts may have no student profile: the interface still switches.
    }
    const url = this.router.url;
    if (url.startsWith('/app') || url.startsWith('/admin')) this.doc.defaultView?.location.reload();
  }
}
