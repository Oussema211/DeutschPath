import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { ThemeService, type ThemePreference } from '../../core/theme/theme.service';
import { I18nService } from '../../core/i18n/i18n.service';
import { Segmented, type SegmentOption } from '../../design-system/segmented/segmented';
import { Button } from '../../design-system/button/button';

interface Swatch {
  token: string;
  name: string;
  role: string;
}

@Component({
  selector: 'dp-foundations-page',
  imports: [Segmented, Button],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './gallery.css',
  template: `
    <div class="dp-container g-page">
      <header class="g-hero dp-enter">
        <p class="dp-eyebrow">Design system · Jasmin &amp; Tinte</p>
        <h1 class="dp-display">Fondations</h1>
        <p class="g-lede">
          Une école européenne exigeante, avec la chaleur de la Méditerranée. Bleu Sidi Bou Saïd,
          papier jasmin, safran et encre profonde.
        </p>
        <dp-segmented
          label="Thème"
          [options]="themeOptions()"
          [value]="theme.preference()"
          (valueChange)="theme.setPreference($event)"
        />
      </header>

      <section class="g-section" aria-labelledby="colors">
        <h2 id="colors" class="dp-h2">Couleur</h2>
        @for (group of colorGroups; track group.title) {
          <h3 class="g-sub">{{ group.title }}</h3>
          <div class="g-swatches">
            @for (s of group.items; track s.token) {
              <figure class="g-swatch">
                <span class="g-swatch__chip" [style.background]="'var(' + s.token + ')'"></span>
                <figcaption>
                  <strong>{{ s.name }}</strong>
                  <code>{{ s.token }}</code>
                  <span class="dp-muted">{{ s.role }}</span>
                </figcaption>
              </figure>
            }
          </div>
        }
      </section>

      <section class="g-section" aria-labelledby="type">
        <h2 id="type" class="dp-h2">Typographie</h2>
        <p class="dp-muted g-note">
          Fraunces (titres éditoriaux) · Inter (interface) · IBM Plex Sans Arabic (derja). Toutes
          sous licence OFL, auto-hébergées.
        </p>
        <div class="g-type dp-card">
          <div class="g-type__row">
            <span class="g-type__meta">display-xl</span>
            <p class="dp-display-xl">Willkommen.</p>
          </div>
          <div class="g-type__row">
            <span class="g-type__meta">display</span>
            <p class="dp-display">De Marhba à Willkommen</p>
          </div>
          <div class="g-type__row">
            <span class="g-type__meta">h1</span>
            <p class="dp-h1">Les verbes séparables</p>
          </div>
          <div class="g-type__row">
            <span class="g-type__meta">h2</span>
            <p class="dp-h2">Unité 3 · Uhrzeit &amp; Termine</p>
          </div>
          <div class="g-type__row">
            <span class="g-type__meta">h3</span>
            <p class="dp-h3">Objectif de la leçon</p>
          </div>
          <div class="g-type__row">
            <span class="g-type__meta">body</span>
            <p class="m-0">
              Tu sauras dire l’heure et prendre un rendez-vous :
              <span class="dp-de" lang="de">Um wie viel Uhr treffen wir uns?</span>
            </p>
          </div>
          <div class="g-type__row" dir="rtl" lang="ar">
            <span class="g-type__meta">derja</span>
            <p class="m-0 g-arabic">
              الفعل هذا ينقسم على زوز: البادئة تمشي لآخر الجملة. مثلاً
              <span class="dp-de" lang="de">Ich stehe um 7 Uhr auf.</span>
            </p>
          </div>
          <div class="g-type__row">
            <span class="g-type__meta">eyebrow</span>
            <p class="dp-eyebrow m-0">Niveau A1 · Module 2</p>
          </div>
        </div>
      </section>

      <section class="g-section" aria-labelledby="shape">
        <h2 id="shape" class="dp-h2">Forme &amp; élévation</h2>
        <div class="g-grid-4">
          @for (r of radii; track r) {
            <div class="g-shape" [style.border-radius]="'var(--radius-' + r + ')'">
              <code>radius-{{ r }}</code>
            </div>
          }
        </div>
        <div class="g-grid-3 mt-6">
          @for (e of [1, 2, 3]; track e) {
            <div class="g-elev" [style.box-shadow]="'var(--shadow-' + e + ')'">
              <code>shadow-{{ e }}</code>
            </div>
          }
        </div>
      </section>

      <section class="g-section" aria-labelledby="motion">
        <h2 id="motion" class="dp-h2">Mouvement</h2>
        <p class="dp-muted g-note">
          Le mouvement explique un changement d’état ou récompense un progrès. Durées : 120 / 220 /
          420 ms. Désactivé si « réduire les animations » est actif (actuellement :
          <strong>{{ reducedMotion ? 'actif' : 'inactif' }}</strong>).
        </p>
        <div class="g-motion dp-card">
          @for (m of motions; track m.token) {
            <div class="g-motion__lane">
              <code>{{ m.token }}</code>
              <span
                class="g-motion__dot"
                [class.g-motion__dot--go]="motionOn()"
                [style.transition-duration]="'var(' + m.token + ')'"
                [style.transition-timing-function]="'var(' + m.ease + ')'"
              ></span>
            </div>
          }
          <button
            dpButton
            variant="secondary"
            size="sm"
            icon="play"
            (click)="motionOn.set(!motionOn())"
          >
            Rejouer
          </button>
        </div>
      </section>
    </div>
  `,
})
export class FoundationsPage {
  protected readonly theme = inject(ThemeService);
  private readonly i18n = inject(I18nService);

  protected readonly themeOptions = computed<SegmentOption<ThemePreference>[]>(() => [
    { value: 'system', label: this.i18n.t('theme.system'), icon: 'monitor' },
    { value: 'light', label: this.i18n.t('theme.light'), icon: 'sun' },
    { value: 'dark', label: this.i18n.t('theme.dark'), icon: 'moon' },
  ]);

  protected readonly radii = ['sm', 'md', 'lg', 'xl'];
  protected readonly motionOn = signal(false);
  protected readonly reducedMotion =
    globalThis.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false;
  protected readonly motions = [
    { token: '--dur-fast', ease: '--ease-out' },
    { token: '--dur-base', ease: '--ease-out' },
    { token: '--dur-slow', ease: '--ease-out' },
    { token: '--dur-progress', ease: '--ease-spring' },
  ];

  protected readonly colorGroups: { title: string; items: Swatch[] }[] = [
    {
      title: 'Marque',
      items: [
        { token: '--primary', name: 'Sidi Bou Saïd', role: 'Actions, liens, navigation' },
        { token: '--accent', name: 'Safran', role: 'Mise en avant, séries (fond uniquement)' },
        { token: '--terracotta', name: 'Terre cuite', role: 'Attention, genre « die »' },
        { token: '--olive', name: 'Olivier', role: 'Réussite, terminé' },
        { token: '--violet', name: 'Crépuscule', role: 'Pluriel, niveau B1' },
        { token: '--danger', name: 'Grenade', role: 'Erreur, destructif' },
      ],
    },
    {
      title: 'Surfaces & texte',
      items: [
        { token: '--paper', name: 'Papier jasmin', role: 'Fond de page' },
        { token: '--surface', name: 'Surface', role: 'Cartes' },
        { token: '--surface-2', name: 'Surface 2', role: 'Zones en retrait' },
        { token: '--line', name: 'Ligne', role: 'Bordures' },
        { token: '--muted', name: 'Atténué', role: 'Texte secondaire' },
        { token: '--ink', name: 'Encre', role: 'Texte principal' },
      ],
    },
    {
      title: 'États d’apprentissage',
      items: [
        { token: '--state-completed', name: 'Terminé', role: 'Coche + olivier' },
        { token: '--state-progress', name: 'En cours', role: 'Horloge + safran' },
        { token: '--state-available', name: 'Disponible', role: 'Lecture + bleu' },
        { token: '--state-locked', name: 'Verrouillé', role: 'Cadenas + pointillés' },
      ],
    },
    {
      title: 'Genre grammatical',
      items: [
        { token: '--gender-der', name: 'der', role: 'Masculin · trait plein' },
        { token: '--gender-die', name: 'die', role: 'Féminin · tirets' },
        { token: '--gender-das', name: 'das', role: 'Neutre · pointillés' },
        { token: '--gender-plural', name: 'die (Pl.)', role: 'Pluriel · double' },
      ],
    },
  ];
}
