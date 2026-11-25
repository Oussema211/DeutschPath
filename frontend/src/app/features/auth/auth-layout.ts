import { ChangeDetectionStrategy, Component, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { I18nService } from '../../core/i18n/i18n.service';
import { LevelBadge } from '../../design-system/badge/badge';
import { Logo } from '../../design-system/brand/logo';
import { ChatMessage } from '../../design-system/chat-message/chat-message';
import { Icon } from '../../design-system/icon/icon';

/**
 * Split layout for auth pages (sign-in, sign-up, codes, password reset).
 * Form on one side; on large screens a photographic panel with a live-looking product preview.
 */
@Component({
  selector: 'dp-auth-layout',
  imports: [RouterLink, Logo, Icon, LevelBadge, ChatMessage],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="al">
      <div class="dp-aurora al__aurora" aria-hidden="true"><i></i><i></i><i></i></div>

      <main class="al__form" id="main">
        <div class="al__header">
          <a routerLink="/" class="al__logo" aria-label="DeutschPath">
            <dp-logo [height]="34" />
          </a>
          <a routerLink="/" class="al__home">
            <dp-icon name="arrow-left" [size]="15" class="dp-icon--directional" />
            <span>{{ i18n.t('common.back') }}</span>
          </a>
        </div>

        <div class="al__card">
          <h1 class="al__title">{{ title() }}</h1>
          @if (subtitle()) {
            <p class="al__sub">{{ subtitle() }}</p>
          }
          <ng-content />
        </div>

        <ul class="al__reassurance">
          <li><dp-icon name="clock" [size]="14" />{{ i18n.t('landing.proof.short') }}</li>
          <li><dp-icon name="languages" [size]="14" />{{ i18n.t('landing.proof.derja') }}</li>
          <li><dp-icon name="circle-check" [size]="14" />{{ i18n.t('landing.badge.certified') }}</li>
        </ul>
      </main>

      <aside class="al__art dp-grain" aria-hidden="true">
        <img
          class="al__img"
          src="images/rothenburg.webp"
          srcset="images/rothenburg-sm.webp 800w, images/rothenburg.webp 1600w"
          sizes="50vw"
          alt=""
          decoding="async"
        />
        <div class="al__shade"></div>

        <div class="al__panel">
          <span class="al__pill" lang="de" dir="ltr">
            <dp-icon name="sparkles" [size]="14" />{{ i18n.t('auth.panel.eyebrow') }}
          </span>
          <p class="al__quote">“{{ i18n.t('auth.sideQuote') }}”</p>

          <div class="al__preview">
            <div class="al__preview-head">
              <span class="al__avatar"><dp-icon name="sparkles" [size]="14" /></span>
              <strong>{{ i18n.t('tutor.voice.title') }}</strong>
              <dp-level-badge level="A1" size="sm" />
            </div>
            <dp-chat-message role="teacher" lang="ar" tone="dark" [text]="i18n.t('landing.bubble')" />
          </div>

          <div class="al__chips">
            <span><dp-icon name="flame" [size]="15" />{{ i18n.t('landing.card.streakValue') }}</span>
            <span lang="de" dir="ltr"><em>die</em> Wohnung</span>
          </div>
        </div>

        <span class="al__credit"><dp-icon name="map" [size]="13" />{{ i18n.t('auth.panel.photo') }}</span>
      </aside>
    </div>
  `,
  styleUrl: './auth.css',
})
export class AuthLayout {
  readonly title = input.required<string>();
  readonly subtitle = input<string>('');
  protected readonly i18n = inject(I18nService);
}
