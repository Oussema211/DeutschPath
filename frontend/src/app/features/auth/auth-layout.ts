import { ChangeDetectionStrategy, Component, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { I18nService } from '../../core/i18n/i18n.service';
import { Logo } from '../../design-system/brand/logo';
import { IllusHeroJourney } from '../../design-system/illustrations/hero-journey';

/** Split layout for sign-in / sign-up: form on one side, brand illustration on the other. */
@Component({
  selector: 'dp-auth-layout',
  imports: [RouterLink, Logo, IllusHeroJourney],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="al">
      <main class="al__form">
        <a routerLink="/" class="al__logo" aria-label="DeutschPath"><dp-logo [height]="34" /></a>
        <div class="al__card dp-enter">
          <h1 class="dp-h1">{{ title() }}</h1>
          @if (subtitle()) {
            <p class="dp-muted al__sub">{{ subtitle() }}</p>
          }
          <ng-content />
        </div>
      </main>
      <aside class="al__art" aria-hidden="true">
        <div class="al__art-inner">
          <dp-illus-hero-journey />
          <p class="al__quote">{{ i18n.t('auth.sideQuote') }}</p>
        </div>
      </aside>
    </div>
  `,
  styles: `
    .al {
      min-height: 100dvh;
      display: grid;
    }
    @media (min-width: 64rem) {
      .al {
        grid-template-columns: minmax(420px, 1fr) 1fr;
      }
    }
    .al__form {
      display: flex;
      flex-direction: column;
      padding: 24px 16px 48px;
    }
    @media (min-width: 48rem) {
      .al__form {
        padding: 32px 48px 64px;
      }
    }
    .al__logo {
      display: inline-flex;
      align-self: flex-start;
    }
    .al__card {
      width: 100%;
      max-width: 420px;
      margin: auto;
      padding-top: 40px;
    }
    .al__sub {
      margin: 10px 0 28px;
    }
    .al__art {
      display: none;
      background: var(--surface-2);
      border-inline-start: 1px solid var(--line);
    }
    @media (min-width: 64rem) {
      .al__art {
        display: grid;
        place-items: center;
        padding: 48px;
      }
    }
    .al__art-inner {
      max-width: 520px;
      width: 100%;
    }
    .al__quote {
      margin: 24px auto 0;
      max-width: 36ch;
      text-align: center;
      font-family: var(--font-display);
      font-size: 1.25rem;
      line-height: 1.4;
      color: var(--ink-soft);
    }
  `,
})
export class AuthLayout {
  readonly title = input.required<string>();
  readonly subtitle = input<string>('');
  protected readonly i18n = inject(I18nService);
}
