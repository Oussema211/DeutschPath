import { ChangeDetectionStrategy, Component, inject, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { I18nService } from '../../core/i18n/i18n.service';
import { Button } from '../../design-system/button/button';
import { Icon } from '../../design-system/icon/icon';
import type { IconName } from '../../design-system/icon/icon.registry';

export type GamePhase = 'loading' | 'error' | 'empty' | 'playing' | 'over';

/**
 * Common layout for every game: back link, title, live score, the loading / empty / error states
 * and the end screen (score, best score, replay). The game itself is projected.
 */
@Component({
  selector: 'dp-game-frame',
  imports: [RouterLink, Button, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './games.css',
  template: `
    <div class="dp-container gm-page">
      <header class="gm-top">
        <a routerLink="/app/games" class="gm-back">
          <dp-icon name="arrow-left" [size]="18" />{{ i18n.t('games.back') }}
        </a>
        <h1 class="gm-name"><dp-icon [name]="icon()" [size]="20" />{{ title() }}</h1>
        @if (phase() === 'playing') {
          <div class="gm-stats" aria-live="polite">
            <ng-content select="[gmStats]" />
            <span class="gm-stat gm-stat--score"><dp-icon name="star" [size]="16" />{{ score() }}</span>
          </div>
        }
      </header>

      @switch (phase()) {
        @case ('loading') {
          <div class="gm-card gm-center"><dp-icon name="loader" [size]="28" class="gm-spin" /></div>
        }
        @case ('error') {
          <div class="gm-card gm-center">
            <p>{{ i18n.t('games.error') }}</p>
            <button dpButton (click)="restart.emit()">{{ i18n.t('common.retry') }}</button>
          </div>
        }
        @case ('empty') {
          <div class="gm-card gm-center">
            <p>{{ i18n.t('games.empty') }}</p>
            <a dpButton routerLink="/app/path">{{ i18n.t('games.goLessons') }}</a>
          </div>
        }
        @case ('playing') {
          <ng-content />
        }
        @case ('over') {
          <section class="gm-card gm-over dp-enter" aria-labelledby="gm-over-title">
            @if (record()) {
              <p class="gm-record"><dp-icon name="trophy" [size]="18" />{{ i18n.t('games.newRecord') }}</p>
            }
            <h2 id="gm-over-title" class="gm-over__title">{{ i18n.t('games.over') }}</h2>
            <p class="gm-over__score"><span>{{ score() }}</span> {{ i18n.t('games.points') }}</p>
            @if (summary()) {
              <p class="gm-over__summary">{{ summary() }}</p>
            }
            <p class="dp-muted">{{ i18n.t('games.best', { n: best() }) }}</p>
            <ng-content select="[gmReview]" />
            <div class="gm-over__actions">
              <button dpButton size="lg" variant="accent" icon="rotate-ccw" (click)="restart.emit()">
                {{ i18n.t('games.again') }}
              </button>
              <a dpButton size="lg" variant="ghost" routerLink="/app/games">{{ i18n.t('games.other') }}</a>
            </div>
          </section>
        }
      }
    </div>
  `,
})
export class GameFrame {
  protected readonly i18n = inject(I18nService);
  readonly title = input.required<string>();
  readonly icon = input.required<IconName>();
  readonly phase = input.required<GamePhase>();
  readonly score = input(0);
  readonly best = input(0);
  readonly record = input(false);
  readonly summary = input<string | null>(null);
  readonly restart = output<void>();
}
