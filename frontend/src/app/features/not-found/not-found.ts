import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { I18nService } from '../../core/i18n/i18n.service';
import { Logo } from '../../design-system/brand/logo';
import { Button } from '../../design-system/button/button';
import { EmptyState } from '../../design-system/empty-state/empty-state';
import { IllusSignpost } from '../../design-system/illustrations/illustrations';

@Component({
  selector: 'dp-not-found',
  imports: [RouterLink, Logo, Button, EmptyState, IllusSignpost],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="dp-container py-5">
      <a routerLink="/" aria-label="DeutschPath" class="inline-flex"><dp-logo /></a>
    </header>
    <main class="dp-container grid min-h-[70dvh] place-items-center">
      <dp-empty-state [title]="i18n.t('notFound.title')" [message]="i18n.t('notFound.body')">
        <dp-illus-signpost dpEmptyArt />
        <a dpButton dpEmptyAction routerLink="/" icon="home">{{ i18n.t('notFound.cta') }}</a>
      </dp-empty-state>
    </main>
  `,
})
export class NotFound {
  protected readonly i18n = inject(I18nService);
}
