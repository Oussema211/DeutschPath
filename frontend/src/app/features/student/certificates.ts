import { DpDatePipe } from '../../shared/formatting';
import { DatePipe, DOCUMENT } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { CertificateApi, type Certificate } from '../../core/api/billing-api';
import { I18nService } from '../../core/i18n/i18n.service';
import { LevelBadge, type CefrLevel } from '../../design-system/badge/badge';
import { Logo } from '../../design-system/brand/logo';
import { Button } from '../../design-system/button/button';
import { EmptyState } from '../../design-system/empty-state/empty-state';
import { Icon } from '../../design-system/icon/icon';
import { createLoader } from '../../shared/loader';
import { PageState } from '../../shared/page-state';

/** My certificates: one per passed level exam, each printable and publicly verifiable. */
@Component({
  selector: 'dp-certificates',
  imports: [DpDatePipe, RouterLink, LevelBadge, Button, EmptyState, Icon, PageState],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['./student.css', '../practice/practice.css'],
  template: `
    <div class="dp-container st-page">
      <header class="st-head dp-enter">
        <div>
          <p class="dp-eyebrow">{{ i18n.t('cert.eyebrow') }}</p>
          <h1 class="dp-h1">{{ i18n.t('cert.title') }}</h1>
          <p class="st-lede">{{ i18n.t('cert.lede') }}</p>
        </div>
      </header>
      <dp-page-state [loading]="state.loading()" [error]="state.error()" [hasData]="!!state.data()" (retry)="state.reload()">
        @if (state.data(); as list) {
          @if (!list.length) {
            <dp-empty-state [title]="i18n.t('cert.empty.title')" [message]="i18n.t('cert.empty.body')">
              <span dpEmptyArt class="ce-art"><dp-icon name="trophy" [size]="40" /></span>
              <a dpEmptyAction dpButton routerLink="/app/path" trailingIcon="arrow-right">{{ i18n.t('cert.empty.cta') }}</a>
            </dp-empty-state>
          } @else {
            <div class="ce-grid dp-enter-stagger">
              @for (c of list; track c.id) {
                <a class="dp-card dp-card--interactive ce-card" [routerLink]="['/app/certificates', c.id]">
                  <dp-level-badge [level]="level(c)" size="lg" />
                  <div>
                    <strong>{{ i18n.t('cert.level', { level: c.cefr }) }}</strong>
                    <span class="dp-muted">{{ c.issuedAt | dpDate }} · {{ c.scorePercent }} %</span>
                  </div>
                  <dp-icon name="chevron-right" class="dp-icon--directional" />
                </a>
              }
            </div>
          }
        }
      </dp-page-state>
    </div>
  `,
  styles: `
    .ce-grid { display: grid; gap: 14px; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); }
    .ce-card { display: flex; align-items: center; gap: 16px; padding: 20px; color: inherit; text-decoration: none; }
    .ce-card > div { display: grid; gap: 2px; flex: 1; }
    .ce-art { display: grid; place-items: center; width: 88px; height: 88px; border-radius: 28px; background: var(--grad-warm); color: #3a1d00; box-shadow: var(--shadow-accent-glow); }
  `,
})
export class CertificatesPage {
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(CertificateApi);
  protected readonly state = createLoader(() => this.api.mine());
  protected readonly dateLocale = computed(() => (this.i18n.locale() === 'ar' ? 'ar-TN' : this.i18n.locale()));

  protected level(c: Certificate): CefrLevel {
    return c.cefr as CefrLevel;
  }
}

/** One certificate, laid out for printing / saving as PDF. */
@Component({
  selector: 'dp-certificate-view',
  imports: [DatePipe, RouterLink, Logo, Button, Icon, PageState],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="dp-container cv-page">
      <div class="cv-actions no-print">
        <a dpButton variant="ghost" icon="arrow-left" routerLink="/app/certificates">{{ i18n.t('common.back') }}</a>
        <button dpButton icon="file-text" (click)="print()">{{ i18n.t('cert.print') }}</button>
      </div>
      <dp-page-state [loading]="state.loading()" [error]="state.error()" [hasData]="!!state.data()" (retry)="state.reload()">
        @if (state.data(); as c) {
          <article class="cv" lang="de" dir="ltr">
            <div class="cv__frame">
              <div class="cv__head">
                <dp-logo [height]="40" />
                <span class="cv__code">Nr. {{ c.code }}</span>
              </div>
              <p class="cv__kicker">Zertifikat · Certificat · Certificate</p>
              <h1 class="cv__title">Sprachniveau {{ c.cefr }}</h1>
              <p class="cv__lead">Hiermit wird bestätigt, dass</p>
              <p class="cv__name">{{ c.holderName }}</p>
              <p class="cv__lead">
                die Abschlussprüfung des Niveaus <strong>{{ c.cefr }}</strong> des Kurses „{{ c.courseTitle }}“
                bei DeutschPath mit <strong>{{ c.scorePercent }} %</strong> bestanden hat.
              </p>
              <div class="cv__seal" aria-hidden="true"><span>{{ c.cefr }}</span></div>
              <dl class="cv__meta">
                <div><dt>Datum</dt><dd>{{ c.issuedAt | date: 'dd.MM.yyyy' }}</dd></div>
                <div><dt>Prüfnummer</dt><dd>{{ c.code }}</dd></div>
                <div><dt>Echtheit prüfen</dt><dd>{{ verifyUrl(c) }}</dd></div>
              </dl>
              <p class="cv__note">
                Abschlusszertifikat der Sprachschule DeutschPath, ausgerichtet am Gemeinsamen Europäischen
                Referenzrahmen (GER). Kein offizielles Goethe-, telc- oder ÖSD-Zertifikat.
              </p>
            </div>
          </article>
          <p class="cv-disclaimer no-print" [attr.lang]="i18n.locale()" [attr.dir]="i18n.dir()">
            <dp-icon name="info" [size]="16" />{{ i18n.t('cert.disclaimer') }}
          </p>
        }
      </dp-page-state>
    </div>
  `,
  styles: `
    .cv-page { padding-block: 24px 64px; display: grid; gap: 18px; justify-items: center; }
    .cv-actions { display: flex; gap: 10px; justify-content: space-between; width: 100%; max-width: 900px; }
    .cv { width: 100%; max-width: 900px; aspect-ratio: 1.414; padding: 22px; box-sizing: border-box;
      background: linear-gradient(135deg, #fffaf0, #ffffff 40%, #f6f3ff); color: #14163a; border-radius: 6px;
      box-shadow: var(--shadow-3); font-family: var(--font-sans); }
    .cv__frame { position: relative; height: 100%; box-sizing: border-box; padding: clamp(18px, 4vw, 44px);
      border: 2px solid #c9a24a; outline: 1px solid #c9a24a; outline-offset: -10px; display: grid; align-content: center;
      justify-items: center; text-align: center; gap: clamp(4px, 1vw, 10px); }
    .cv__head { position: absolute; top: clamp(16px, 3vw, 30px); inset-inline: clamp(16px, 3vw, 34px); display: flex; justify-content: space-between; align-items: center; --logo-word: #14163a; }
    .cv__code { font-size: 0.8rem; letter-spacing: 0.12em; color: #6b6f8f; }
    .cv__kicker { margin: 0; font-size: clamp(0.7rem, 1.4vw, 0.85rem); letter-spacing: 0.3em; text-transform: uppercase; color: #9a7a2c; font-weight: 700; }
    .cv__title { margin: 0; font-family: var(--font-display); font-size: clamp(1.8rem, 5vw, 3.4rem); font-weight: 750; letter-spacing: -0.03em; }
    .cv__lead { margin: 0; max-width: 60ch; font-size: clamp(0.85rem, 1.6vw, 1.05rem); color: #3b3f66; }
    .cv__name { margin: 4px 0; font-family: var(--font-display); font-size: clamp(1.5rem, 4.4vw, 2.8rem); font-weight: 700; color: #4f46e5; border-bottom: 2px solid #c9a24a; padding: 0 24px 6px; }
    .cv__seal { position: absolute; bottom: clamp(16px, 4vw, 40px); inset-inline-end: clamp(16px, 4vw, 44px); width: clamp(64px, 11vw, 104px); aspect-ratio: 1; border-radius: 50%;
      display: grid; place-items: center; background: radial-gradient(circle at 35% 30%, #ffe08a, #f2a93b 60%, #b97a16);
      box-shadow: 0 0 0 5px #fff3cf, 0 0 0 7px #c9a24a; color: #3a2400; font-family: var(--font-display); font-weight: 800; font-size: clamp(1.1rem, 2.6vw, 1.8rem); }
    .cv__meta { display: flex; flex-wrap: wrap; justify-content: center; gap: 8px 28px; margin: 10px 0 0; font-size: clamp(0.7rem, 1.3vw, 0.85rem); }
    .cv__meta div { display: grid; }
    .cv__meta dt { color: #6b6f8f; text-transform: uppercase; letter-spacing: 0.1em; font-size: 0.85em; }
    .cv__meta dd { margin: 0; font-weight: 700; }
    .cv__note { margin: 6px 0 0; max-width: 70ch; font-size: clamp(0.62rem, 1.1vw, 0.72rem); color: #6b6f8f; }
    .cv-disclaimer { display: flex; gap: 8px; align-items: flex-start; max-width: 900px; margin: 0; color: var(--muted); font-size: var(--text-small); }
    @media print {
      .cv-page { padding: 0; }
      .cv { box-shadow: none; max-width: none; border-radius: 0; }
    }
    @page { size: A4 landscape; margin: 0; }
  `,
})
export class CertificateViewPage {
  readonly id = input.required<string>();
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(CertificateApi);
  private readonly doc = inject(DOCUMENT);
  protected readonly state = createLoader(() => this.api.one(this.id()));

  protected verifyUrl(c: Certificate): string {
    return `${this.doc.location.origin}/verify/${c.code}`;
  }

  protected print(): void {
    this.doc.defaultView?.print();
  }
}
