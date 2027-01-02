import { ChangeDetectionStrategy, Component, computed, inject, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { ApiError } from '../core/api/api-error';
import { I18nService } from '../core/i18n/i18n.service';
import { Button } from '../design-system/button/button';
import { EmptyState } from '../design-system/empty-state/empty-state';
import { IllusOffline, IllusSignpost } from '../design-system/illustrations/illustrations';
import { Skeleton } from '../design-system/skeleton/skeleton';

/**
 * Standard loading skeleton / error panel for a page section. Content is projected and shown only
 * when neither loading nor failed.
 */
@Component({
  selector: 'dp-page-state',
  imports: [Button, EmptyState, IllusOffline, IllusSignpost, Skeleton, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `
    :host {
      display: grid;
      grid-template-columns: minmax(0, 1fr);
      gap: 24px;
    }
  `,
  template: `
    @if (loading() && !hasData()) {
      <div class="grid gap-4" aria-busy="true" [attr.aria-label]="i18n.t('common.loading')">
        <dp-skeleton height="180px" radius="var(--radius-xl)" />
        <div class="grid gap-4 md:grid-cols-2">
          <dp-skeleton height="120px" radius="var(--radius-lg)" />
          <dp-skeleton height="120px" radius="var(--radius-lg)" />
        </div>
      </div>
    } @else if (error()) {
      <div class="dp-card">
        @if (notFound()) {
          <dp-empty-state
            [title]="i18n.t('error.notFoundTitle')"
            [message]="i18n.t('error.notFoundBody')"
          >
            <dp-illus-signpost dpEmptyArt />
            <a dpButton dpEmptyAction routerLink="/app" icon="home">{{ i18n.t('notFound.cta') }}</a>
          </dp-empty-state>
        } @else {
          <dp-empty-state [title]="title()" [message]="message()">
            <dp-illus-offline dpEmptyArt />
            <button
              dpButton
              dpEmptyAction
              variant="secondary"
              icon="rotate-ccw"
              (click)="retry.emit()"
            >
              {{ i18n.t('common.retry') }}
            </button>
          </dp-empty-state>
        }
      </div>
    } @else {
      <ng-content />
    }
  `,
})
export class PageState {
  readonly loading = input<boolean>(false);
  readonly error = input<ApiError | null>(null);
  readonly hasData = input<boolean>(false);
  readonly retry = output<void>();

  protected readonly i18n = inject(I18nService);
  protected readonly notFound = computed(() => this.error()?.status === 404);
  protected readonly title = computed(() =>
    this.error()?.status === 0
      ? this.i18n.t('error.offlineTitle')
      : this.i18n.t('error.genericTitle'),
  );
  protected readonly message = computed(() =>
    this.error()?.status === 0
      ? this.i18n.t('error.offlineBody')
      : this.i18n.t('error.genericBody'),
  );
}
