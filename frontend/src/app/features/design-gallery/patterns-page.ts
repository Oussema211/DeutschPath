import { ChangeDetectionStrategy, Component } from '@angular/core';
import { ChatMessage } from '../../design-system/chat-message/chat-message';
import { IllusSignpost } from '../../design-system/illustrations/illustrations';
import { LessonRow } from '../../design-system/lesson-row/lesson-row';
import { NextUpCard } from '../../design-system/next-up-card/next-up-card';
import { Logo } from '../../design-system/brand/logo';

/**
 * Compositions of design-system organisms. All content is SAMPLE content, labelled as such;
 * the real screens receive data from the API (Phase 2+).
 */
@Component({
  selector: 'dp-patterns-page',
  imports: [ChatMessage, LessonRow, NextUpCard, IllusSignpost, Logo],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './gallery.css',
  template: `
    <div class="dp-container g-page">
      <header class="g-hero dp-enter">
        <p class="dp-eyebrow">Design system</p>
        <h1 class="dp-display">Modèles</h1>
        <p class="g-lede">
          Les briques des écrans élèves. Une seule action recommandée par écran, des états de leçon
          toujours lisibles, et un professeur IA qui mélange derja et allemand sans casser la
          lecture.
        </p>
      </header>

      <section class="g-section" aria-labelledby="nextup">
        <h2 id="nextup" class="dp-h2">Carte « À suivre »</h2>
        <span class="g-specimen"
          >Échantillon — sur le tableau de bord, ces données viennent du moteur de
          recommandation</span
        >
        <dp-next-up-card
          eyebrow="Reprendre"
          title="Les verbes séparables"
          objective="Tu sauras décrire ta routine du matin : Ich stehe um 7 Uhr auf."
          level="A1"
          [durationMin]="8"
          reason="Il te reste 2 étapes"
          [progress]="60"
          actionLabel="Voir les composants"
          route="/design/components"
        />
      </section>

      <section class="g-section" aria-labelledby="rows">
        <h2 id="rows" class="dp-h2">Liste de leçons</h2>
        <span class="g-specimen">Échantillon</span>
        <div class="dp-card p-2">
          <dp-lesson-row
            title="Bonjour & présentations"
            state="mastered"
            [durationMin]="15"
            subtitle="Vidéo + quiz"
            route="/design/components"
          />
          <dp-lesson-row
            title="Les nombres de 0 à 100"
            state="completed"
            [durationMin]="18"
            route="/design/components"
          />
          <dp-lesson-row
            title="Les verbes séparables"
            state="in_progress"
            [durationMin]="20"
            [current]="true"
            route="/design/components"
          />
          <dp-lesson-row
            title="Uhrzeit : dire l’heure"
            state="available"
            [durationMin]="16"
            route="/design/components"
          />
          <dp-lesson-row title="Prendre un rendez-vous" state="locked" [durationMin]="22" />
        </div>
      </section>

      <section class="g-section" aria-labelledby="chat">
        <h2 id="chat" class="dp-h2">Professeur IA — texte bidirectionnel</h2>
        <p class="dp-muted g-note">
          L’allemand est isolé (gauche → droite) et surligné à l’intérieur des phrases en derja
          (droite → gauche). Le serveur balise l’allemand avec ⟦…⟧.
        </p>
        <span class="g-specimen">Échantillon</span>
        <div class="dp-card grid gap-3 p-5" style="background: var(--surface-2)">
          <dp-chat-message
            role="student"
            lang="fr"
            text="Pourquoi on dit ⟦Ich stehe auf⟧ et pas ⟦Ich aufstehe⟧ ?"
          />
          <dp-chat-message
            role="teacher"
            lang="ar"
            text="سؤال باهي! الفعل ⟦aufstehen⟧ فعل ينقسم: البادئة ⟦auf⟧ تمشي لآخر الجملة. يعني نقولو ⟦Ich stehe um 7 Uhr auf.⟧ — كيما تقول «نوض على السبعة»."
          />
          <dp-chat-message
            role="teacher"
            lang="ar"
            text="جرّب توّا: كيفاش تقول «نشري الخبز» بـ ⟦einkaufen⟧؟"
          />
        </div>
      </section>

      <section class="g-section" aria-labelledby="brand">
        <h2 id="brand" class="dp-h2">Marque &amp; illustration</h2>
        <div class="g-grid-2">
          <div class="dp-card g-panel grid place-items-center gap-6">
            <dp-logo [height]="56" />
            <dp-logo [height]="40" [wordmark]="false" />
          </div>
          <div class="dp-card g-panel">
            <dp-illus-signpost class="mx-auto block max-w-[280px]" />
            <p class="dp-muted m-0 mt-3 text-center text-sm">
              Illustrations originales en SVG : palette de la marque, contours encre, sans dégradés.
              Elles suivent le thème clair/sombre.
            </p>
          </div>
        </div>
      </section>
    </div>
  `,
})
export class PatternsPage {}
