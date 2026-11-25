import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { I18nService } from '../../core/i18n/i18n.service';
import type { MessageKey } from '../../core/i18n/messages.fr';
import { Icon } from '../../design-system/icon/icon';
import type { IconName } from '../../design-system/icon/icon.registry';
import { BestScores, type GameId, playSfx } from './game-kit';

interface GameItem {
  id: GameId;
  icon: IconName;
  theme: 'indigo' | 'amber' | 'violet' | 'coral' | 'emerald';
  badge: string;
  title: MessageKey;
  body: MessageKey;
  time: MessageKey;
}

const GAMES: GameItem[] = [
  {
    id: 'articles',
    icon: 'target',
    theme: 'indigo',
    badge: 'REFLEXE · 60s',
    title: 'games.articles.title',
    body: 'games.articles.body',
    time: 'games.time.60s',
  },
  {
    id: 'blitz',
    icon: 'zap',
    theme: 'amber',
    badge: 'VITESSE · SPEED',
    title: 'games.blitz.title',
    body: 'games.blitz.body',
    time: 'games.time.2min',
  },
  {
    id: 'memory',
    icon: 'layers',
    theme: 'violet',
    badge: 'MÉMOIRE · MATCH',
    title: 'games.memory.title',
    body: 'games.memory.body',
    time: 'games.time.2min',
  },
  {
    id: 'listen',
    icon: 'ear',
    theme: 'coral',
    badge: 'ÉCOUTE · AUDIO',
    title: 'games.listen.title',
    body: 'games.listen.body',
    time: 'games.time.3min',
  },
  {
    id: 'scramble',
    icon: 'puzzle',
    theme: 'emerald',
    badge: 'LETTRES · PUZZLE',
    title: 'games.scramble.title',
    body: 'games.scramble.body',
    time: 'games.time.3min',
  },
];

@Component({
  selector: 'dp-games-hub',
  imports: [RouterLink, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['../student/student.css'],
  template: `
    <div class="dp-container st-page gh-arena">
      <!-- Arcade Header -->
      <header class="gh-header dp-enter">
        <div class="gh-header__glow" aria-hidden="true"></div>
        <div class="gh-header__main">
          <div class="gh-header__badge">
            <dp-icon name="gamepad" [size]="16" />
            <span>DeutschPath Arcade</span>
          </div>
          <h1 class="dp-h1 gh-title">{{ i18n.t('games.title') }}</h1>
          <p class="gh-lede">{{ i18n.t('games.lede') }}</p>
        </div>

        <!-- Arcade Player Stats Ribbon -->
        <div class="gh-stats-ribbon">
          <div class="gh-stat-box">
            <span class="gh-stat-box__icon gh-stat-box__icon--star">
              <dp-icon name="star" [size]="18" />
            </span>
            <div>
              <strong class="gh-stat-box__num">{{ totalScore() }}</strong>
              <span class="gh-stat-box__label">Points Arcade</span>
            </div>
          </div>
          <div class="gh-stat-box">
            <span class="gh-stat-box__icon gh-stat-box__icon--trophy">
              <dp-icon name="trophy" [size]="18" />
            </span>
            <div>
              <strong class="gh-stat-box__num">{{ recordsCount() }} / {{ games.length }}</strong>
              <span class="gh-stat-box__label">Records Débloqués</span>
            </div>
          </div>
        </div>
      </header>

      <!-- Arcade Game Pods (3D Cartridge Style) -->
      <div class="gh-pods-grid">
        @for (g of games; track g.id) {
          <a
            class="gh-pod gh-pod--{{ g.theme }}"
            [routerLink]="['/app/games', g.id]"
            (click)="onGameClick()"
          >
            <div class="gh-pod__top">
              <span class="gh-pod__tag">{{ g.badge }}</span>
              @if (best(g.id) > 0) {
                <span class="gh-pod__record" title="Meilleur score">
                  <dp-icon name="trophy" [size]="13" />
                  <span>{{ best(g.id) }}</span>
                </span>
              }
            </div>

            <div class="gh-pod__center">
              <div class="gh-pod__avatar">
                <dp-icon [name]="g.icon" [size]="32" />
              </div>
              <h2 class="gh-pod__title">{{ i18n.t(g.title) }}</h2>
              <p class="gh-pod__body">{{ i18n.t(g.body) }}</p>
            </div>

            <div class="gh-pod__bottom">
              <span class="gh-pod__time">
                <dp-icon name="timer" [size]="14" />
                {{ i18n.t(g.time) }}
              </span>
              <span class="gh-pod__action">
                <span>{{ i18n.t('games.play') }}</span>
                <dp-icon name="arrow-right" [size]="16" />
              </span>
            </div>

            <div class="gh-pod__gloss" aria-hidden="true"></div>
          </a>
        }
      </div>
    </div>
  `,
  styles: `
    .gh-arena {
      display: grid;
      gap: 32px;
      padding-bottom: 64px;
    }

    /* ---------- Arcade Header ---------- */
    .gh-header {
      position: relative;
      display: grid;
      gap: 24px;
      padding: 36px 32px;
      border-radius: 28px;
      background:
        radial-gradient(80% 80% at 80% 20%, rgb(124 58 237 / 0.35), transparent 70%),
        radial-gradient(60% 60% at 10% 90%, rgb(245 165 36 / 0.18), transparent 70%),
        linear-gradient(135deg, #15164d 0%, #0d0f33 100%);
      color: #ffffff;
      overflow: hidden;
      box-shadow:
        0 20px 40px -15px rgb(13 17 48 / 0.5),
        inset 0 1px 0 rgb(255 255 255 / 0.15);
    }
    @media (min-width: 48rem) {
      .gh-header {
        grid-template-columns: 1fr auto;
        align-items: center;
      }
    }
    .gh-header__glow {
      position: absolute;
      top: -40%;
      right: 10%;
      width: 300px;
      height: 300px;
      border-radius: 50%;
      background: radial-gradient(circle, rgb(167 139 250 / 0.3), transparent 70%);
      filter: blur(40px);
      pointer-events: none;
    }
    .gh-header__main {
      position: relative;
      display: grid;
      gap: 12px;
      z-index: 1;
    }
    .gh-header__badge {
      display: inline-flex;
      align-items: center;
      gap: 8px;
      width: fit-content;
      padding: 4px 12px;
      border-radius: 9999px;
      background: rgb(255 255 255 / 0.12);
      border: 1px solid rgb(255 255 255 / 0.2);
      color: #ffd27a;
      font-size: var(--text-caption);
      font-weight: 750;
      letter-spacing: 0.04em;
      text-transform: uppercase;
    }
    .gh-title {
      margin: 0;
      color: #ffffff;
      font-size: clamp(1.85rem, 1.4rem + 1.8vw, 2.8rem);
      letter-spacing: -0.03em;
    }
    .gh-lede {
      margin: 0;
      max-width: 50ch;
      color: rgb(222 225 255 / 0.85);
      font-size: 1.05rem;
      line-height: 1.5;
    }

    /* ---------- Stats Ribbon ---------- */
    .gh-stats-ribbon {
      position: relative;
      z-index: 1;
      display: flex;
      flex-wrap: wrap;
      gap: 12px;
    }
    .gh-stat-box {
      display: flex;
      align-items: center;
      gap: 14px;
      padding: 14px 20px;
      border-radius: 20px;
      background: rgb(255 255 255 / 0.08);
      border: 1px solid rgb(255 255 255 / 0.14);
      backdrop-filter: blur(12px);
      -webkit-backdrop-filter: blur(12px);
    }
    .gh-stat-box__icon {
      display: grid;
      place-items: center;
      width: 40px;
      height: 40px;
      border-radius: 12px;
      flex-shrink: 0;
    }
    .gh-stat-box__icon--star {
      background: rgb(245 165 36 / 0.25);
      color: #ffbe4d;
    }
    .gh-stat-box__icon--trophy {
      background: rgb(139 92 246 / 0.25);
      color: #c4b5fd;
    }
    .gh-stat-box__num {
      display: block;
      font-family: var(--font-display);
      font-size: 1.35rem;
      font-weight: 800;
      line-height: 1.1;
      color: #ffffff;
    }
    .gh-stat-box__label {
      font-size: var(--text-caption);
      color: rgb(222 225 255 / 0.7);
      font-weight: 600;
    }

    /* ---------- 3D Arcade Pods Grid (NOT CARDS) ---------- */
    .gh-pods-grid {
      display: grid;
      grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
      gap: 24px;
    }
    .gh-pod {
      position: relative;
      display: flex;
      flex-direction: column;
      justify-content: space-between;
      gap: 18px;
      padding: 24px 22px;
      border-radius: 26px;
      color: #ffffff;
      text-decoration: none;
      overflow: hidden;
      cursor: pointer;
      border: 2px solid transparent;
      transform: translateY(0);
      transition:
        transform 180ms cubic-bezier(0.34, 1.56, 0.64, 1),
        box-shadow 180ms ease,
        border-color 180ms ease;
    }
    .gh-pod:hover {
      transform: translateY(-6px);
    }
    .gh-pod:active {
      transform: translateY(2px);
    }
    .gh-pod:focus-visible {
      outline: none;
      box-shadow: 0 0 0 4px #ffffff, var(--focus-ring);
    }

    /* Themes for 3D Pods */
    .gh-pod--indigo {
      background: linear-gradient(145deg, #4f46e5 0%, #312e81 100%);
      box-shadow: 0 10px 0 #1e1b4b, 0 20px 30px -10px rgb(79 70 229 / 0.5);
    }
    .gh-pod--indigo:hover {
      box-shadow: 0 14px 0 #1e1b4b, 0 26px 36px -10px rgb(79 70 229 / 0.6);
      border-color: #818cf8;
    }
    .gh-pod--indigo:active {
      box-shadow: 0 4px 0 #1e1b4b, 0 10px 16px -4px rgb(79 70 229 / 0.4);
    }

    .gh-pod--amber {
      background: linear-gradient(145deg, #d97706 0%, #78350f 100%);
      box-shadow: 0 10px 0 #451a03, 0 20px 30px -10px rgb(217 119 6 / 0.5);
    }
    .gh-pod--amber:hover {
      box-shadow: 0 14px 0 #451a03, 0 26px 36px -10px rgb(217 119 6 / 0.6);
      border-color: #fcd34d;
    }
    .gh-pod--amber:active {
      box-shadow: 0 4px 0 #451a03, 0 10px 16px -4px rgb(217 119 6 / 0.4);
    }

    .gh-pod--violet {
      background: linear-gradient(145deg, #7c3aed 0%, #4c1d95 100%);
      box-shadow: 0 10px 0 #2e1065, 0 20px 30px -10px rgb(124 58 237 / 0.5);
    }
    .gh-pod--violet:hover {
      box-shadow: 0 14px 0 #2e1065, 0 26px 36px -10px rgb(124 58 237 / 0.6);
      border-color: #c4b5fd;
    }
    .gh-pod--violet:active {
      box-shadow: 0 4px 0 #2e1065, 0 10px 16px -4px rgb(124 58 237 / 0.4);
    }

    .gh-pod--coral {
      background: linear-gradient(145deg, #e11d48 0%, #881337 100%);
      box-shadow: 0 10px 0 #4c0519, 0 20px 30px -10px rgb(225 29 72 / 0.5);
    }
    .gh-pod--coral:hover {
      box-shadow: 0 14px 0 #4c0519, 0 26px 36px -10px rgb(225 29 72 / 0.6);
      border-color: #fda4af;
    }
    .gh-pod--coral:active {
      box-shadow: 0 4px 0 #4c0519, 0 10px 16px -4px rgb(225 29 72 / 0.4);
    }

    .gh-pod--emerald {
      background: linear-gradient(145deg, #059669 0%, #064e3b 100%);
      box-shadow: 0 10px 0 #022c22, 0 20px 30px -10px rgb(5 150 105 / 0.5);
    }
    .gh-pod--emerald:hover {
      box-shadow: 0 14px 0 #022c22, 0 26px 36px -10px rgb(5 150 105 / 0.6);
      border-color: #6ee7b7;
    }
    .gh-pod--emerald:active {
      box-shadow: 0 4px 0 #022c22, 0 10px 16px -4px rgb(5 150 105 / 0.4);
    }

    /* Gloss Overlay */
    .gh-pod__gloss {
      position: absolute;
      top: 0;
      inset-inline: 0;
      height: 48%;
      background: linear-gradient(180deg, rgb(255 255 255 / 0.16) 0%, transparent 100%);
      pointer-events: none;
      border-radius: 24px 24px 0 0;
    }

    .gh-pod__top {
      position: relative;
      z-index: 1;
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 8px;
    }
    .gh-pod__tag {
      font-size: 0.7rem;
      font-weight: 800;
      letter-spacing: 0.06em;
      padding: 3px 10px;
      border-radius: 9999px;
      background: rgb(255 255 255 / 0.18);
      backdrop-filter: blur(6px);
      text-transform: uppercase;
    }
    .gh-pod__record {
      display: inline-flex;
      align-items: center;
      gap: 5px;
      padding: 3px 10px;
      border-radius: 9999px;
      background: #f59e0b;
      color: #1c1917;
      font-size: 0.75rem;
      font-weight: 850;
      box-shadow: 0 2px 8px rgb(0 0 0 / 0.25);
    }

    .gh-pod__center {
      position: relative;
      z-index: 1;
      display: grid;
      gap: 10px;
    }
    .gh-pod__avatar {
      display: grid;
      place-items: center;
      width: 58px;
      height: 58px;
      border-radius: 18px;
      background: rgb(255 255 255 / 0.16);
      border: 1px solid rgb(255 255 255 / 0.25);
      color: #ffffff;
      box-shadow: 0 8px 16px rgb(0 0 0 / 0.2);
      transition: transform var(--dur-fast) var(--ease-spring);
    }
    .gh-pod:hover .gh-pod__avatar {
      transform: scale(1.12) rotate(4deg);
    }
    .gh-pod__title {
      margin: 0;
      font-size: 1.35rem;
      font-weight: 800;
      letter-spacing: -0.02em;
      line-height: 1.15;
    }
    .gh-pod__body {
      margin: 0;
      font-size: var(--text-small);
      color: rgb(255 255 255 / 0.85);
      line-height: 1.45;
    }

    .gh-pod__bottom {
      position: relative;
      z-index: 1;
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 12px;
      padding-top: 14px;
      border-top: 1px solid rgb(255 255 255 / 0.15);
    }
    .gh-pod__time {
      display: inline-flex;
      align-items: center;
      gap: 6px;
      font-size: var(--text-caption);
      color: rgb(255 255 255 / 0.8);
      font-weight: 600;
    }
    .gh-pod__action {
      display: inline-flex;
      align-items: center;
      gap: 6px;
      padding: 6px 14px;
      border-radius: 9999px;
      background: #ffffff;
      color: #0f172a;
      font-size: var(--text-small);
      font-weight: 800;
      box-shadow: 0 4px 12px rgb(0 0 0 / 0.2);
      transition: transform var(--dur-fast) var(--ease-spring), background-color var(--dur-fast);
    }
    .gh-pod:hover .gh-pod__action {
      transform: translateX(4px);
      background: #ffd27a;
    }
    :host-context([dir='rtl']) .gh-pod:hover .gh-pod__action {
      transform: translateX(-4px);
    }
  `,
})
export class GamesHub {
  protected readonly i18n = inject(I18nService);
  private readonly scores = inject(BestScores);
  protected readonly games = GAMES;

  protected readonly totalScore = computed(() => {
    return this.games.reduce((acc, g) => acc + this.best(g.id), 0);
  });

  protected readonly recordsCount = computed(() => {
    return this.games.filter((g) => this.best(g.id) > 0).length;
  });

  protected best(id: GameId): number {
    return this.scores.get(id);
  }

  protected onGameClick(): void {
    playSfx('click');
  }
}
