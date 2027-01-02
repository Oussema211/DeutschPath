import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { catchError, forkJoin, of } from 'rxjs';
import { AiApi, PlacementApi } from '../../core/api/ai-api';
import type { AiFeature, AiStatus, PlacementOverview } from '../../core/api/ai-models';
import { I18nService } from '../../core/i18n/i18n.service';
import type { MessageKey } from '../../core/i18n/messages.fr';
import { Badge, LevelBadge } from '../../design-system/badge/badge';
import { Icon } from '../../design-system/icon/icon';
import type { IconName } from '../../design-system/icon/icon.registry';
import { createLoader } from '../../shared/loader';
import { PageState } from '../../shared/page-state';
import { badgeLevel } from './levels';

interface HubCard {
  route: string;
  icon: IconName;
  tone: string;
  title: MessageKey;
  body: MessageKey;
  feature?: AiFeature;
  ai: boolean;
}

const CARDS: HubCard[] = [
  { route: '/app/exams', icon: 'graduation-cap', tone: 'st-tone-green', title: 'mock.title', body: 'mock.card', ai: false },
  { route: '/app/games', icon: 'gamepad', tone: 'st-tone-amber', title: 'practice.card.games.title', body: 'practice.card.games.body', ai: false },
  { route: '/app/practice/writing', icon: 'pen-line', tone: 'st-tone-indigo', title: 'practice.card.writing.title', body: 'practice.card.writing.body', feature: 'WRITING', ai: true },
  { route: '/app/practice/speaking', icon: 'mic', tone: 'st-tone-coral', title: 'practice.card.speaking.title', body: 'practice.card.speaking.body', feature: 'SPEAKING', ai: true },
  { route: '/app/practice/drill', icon: 'brain', tone: 'st-tone-violet', title: 'practice.card.drill.title', body: 'practice.card.drill.body', feature: 'PRACTICE', ai: true },
  { route: '/app/placement', icon: 'target', tone: 'st-tone-amber', title: 'practice.card.placement.title', body: 'practice.card.placement.body', ai: false },
  { route: '/app/revision', icon: 'rotate-ccw', tone: 'st-tone-green', title: 'practice.card.revision.title', body: 'practice.card.revision.body', ai: false },
  { route: '/app/library', icon: 'library', tone: 'st-tone-coral', title: 'practice.card.library.title', body: 'practice.card.library.body', ai: false },
  { route: '/app/tutor', icon: 'bot', tone: 'st-tone-indigo', title: 'practice.card.tutor.title', body: 'practice.card.tutor.body', ai: false },
];

/** Practice hub: every practice suite in one place, with today's remaining AI allowance. */
@Component({
  selector: 'dp-practice-hub',
  imports: [RouterLink, Badge, LevelBadge, Icon, PageState],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['../student/student.css', './practice.css'],
  template: `
    <div class="dp-container st-page">
      <dp-page-state [loading]="state.loading()" [error]="state.error()" [hasData]="!!state.data()" (retry)="state.reload()">
        @if (state.data(); as d) {
          <header class="st-head dp-enter">
            <div>
              <p class="dp-eyebrow">{{ i18n.t('nav.practice') }}</p>
              <h1 class="dp-h1">{{ i18n.t('practice.title') }}</h1>
              <p class="st-lede">{{ i18n.t('practice.lede') }}</p>
            </div>
            @if (d.placement.latest; as r) {
              <div class="st-head__meta">
                <span class="pr-muted">{{ i18n.t('placement.lastResult', { level: r.overall }) }}</span>
                <dp-level-badge [level]="level(r.overall)" />
              </div>
            }
          </header>

          @if (!d.status.available) {
            <p class="pr-notice pr-notice--warn" role="status">
              <dp-icon name="info" [size]="18" />{{ i18n.t('practice.unavailable') }}
            </p>
          }

          <div class="st-grid">
            @for (c of cards; track c.route) {
              <a class="dp-card st-card {{ c.tone }}" [routerLink]="c.route"
                 [class.is-disabled]="c.ai && !d.status.available"
                 [attr.aria-disabled]="c.ai && !d.status.available ? 'true' : null">
                <h2 class="st-card__title"><dp-icon [name]="c.icon" [size]="18" />{{ i18n.t(c.title) }}</h2>
                <p class="dp-muted m-0">{{ i18n.t(c.body) }}</p>
                @if (c.feature && d.status.available) {
                  <dp-badge tone="neutral">{{ i18n.t('practice.remaining', { n: remaining(d.status, c.feature) }) }}</dp-badge>
                }
              </a>
            }
          </div>
        }
      </dp-page-state>
    </div>
  `,
  styles: `
    a.st-card { color: inherit; text-decoration: none; }
    a.st-card.is-disabled { opacity: 0.55; }
    a.st-card:focus-visible { outline: none; box-shadow: var(--focus-ring); }
  `,
})
export class PracticeHub {
  protected readonly i18n = inject(I18nService);
  private readonly ai = inject(AiApi);
  private readonly placement = inject(PlacementApi);
  protected readonly cards = CARDS;
  protected readonly level = badgeLevel;

  protected readonly state = createLoader(() =>
    forkJoin({
      status: this.ai.status(),
      placement: this.placement.overview().pipe(catchError(() => of<PlacementOverview>({ current: null, latest: null }))),
    }),
  );

  protected readonly data = computed(() => this.state.data());

  protected remaining(status: AiStatus, feature: AiFeature): number {
    return status.remaining.find((r) => r.feature === feature)?.remaining ?? 0;
  }
}
