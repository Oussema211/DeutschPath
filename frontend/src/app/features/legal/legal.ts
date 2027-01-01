import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { I18nService, LOCALES, type Locale } from '../../core/i18n/i18n.service';
import { Logo } from '../../design-system/brand/logo';
import { DpDatePipe } from '../../shared/formatting';
import { SupportContact } from '../../shared/support-contact';
import { LEGAL, LEGAL_UPDATED, type LegalDoc } from './legal-text';

/** Public /privacy and /terms pages. */
@Component({
  selector: 'dp-legal',
  imports: [DpDatePipe, Logo, RouterLink, SupportContact],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `
    .lg { max-width: 46rem; margin-inline: auto; padding: 24px 20px 64px; }
    .lg-top { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin-bottom: 40px; }
    .lg-lang { min-height: 44px; padding: 0 12px; border: 1px solid var(--line-strong); border-radius: var(--radius-md); background: var(--surface); color: var(--ink); font: inherit; }
    h2 { margin: 36px 0 10px; font-size: var(--text-h3); }
    ul { display: grid; gap: 10px; margin: 0; padding-inline-start: 1.25rem; list-style: disc; line-height: 1.65; }
    .lg-foot { display: flex; flex-wrap: wrap; gap: 8px 24px; margin-top: 44px; padding-top: 20px; border-top: 1px solid var(--line); }
    .lg-foot a { color: var(--primary); font-weight: 650; }
  `,
  template: `
    <div class="lg">
      <header class="lg-top">
        <a routerLink="/" aria-label="DeutschPath"><dp-logo [height]="30" /></a>
        <select class="lg-lang" [attr.aria-label]="i18n.t('locale.label')" (change)="setLocale($any($event.target).value)">
          @for (l of locales; track l.code) {
            <option [value]="l.code" [selected]="l.code === i18n.locale()">{{ l.label }}</option>
          }
        </select>
      </header>
      <main id="main">
        <h1 class="dp-h1">{{ text().title }}</h1>
        <p class="dp-muted text-sm">{{ i18n.t('legal.updated') }} {{ updated | dpDate }}</p>
        <p>{{ text().intro }}</p>
        @for (s of text().sections; track s.title) {
          <h2>{{ s.title }}</h2>
          <ul>
            @for (i of s.items; track i) {
              <li>{{ i }}</li>
            }
          </ul>
        }
        @if (config()?.supportEmail || config()?.supportPhone) {
          <h2>{{ i18n.t('legal.contact') }}</h2>
          <dp-support-contact />
        }
      </main>
      <nav class="lg-foot" [attr.aria-label]="i18n.t('legal.nav')">
        <a routerLink="/privacy">{{ i18n.t('legal.privacy') }}</a>
        <a routerLink="/terms">{{ i18n.t('legal.terms') }}</a>
        <a routerLink="/">{{ i18n.t('notFound.cta') }}</a>
      </nav>
    </div>
  `,
})
export class LegalPage {
  /** From route data. */
  readonly doc = input.required<LegalDoc>();
  protected readonly i18n = inject(I18nService);
  protected readonly locales = LOCALES;
  protected readonly updated = LEGAL_UPDATED;
  protected readonly config = toSignal(inject(AuthService).config());
  protected readonly text = computed(() => LEGAL[this.doc()][this.i18n.locale()]);

  protected setLocale(l: string): void {
    this.i18n.setLocale(l as Locale);
  }
}
