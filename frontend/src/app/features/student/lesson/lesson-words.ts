import { ChangeDetectionStrategy, Component, effect, inject, input, signal } from '@angular/core';
import { VocabularyApi } from '../../../core/api/apis';
import type { LessonWord } from '../../../core/api/models';
import { I18nService } from '../../../core/i18n/i18n.service';
import { Icon } from '../../../design-system/icon/icon';
import { canSpeak, speakGerman } from '../../games/game-kit';

/** The words a lesson teaches, with pronunciation. Hidden when there are none or they cannot load. */
@Component({
  selector: 'dp-lesson-words',
  imports: [Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (words().length) {
      <section class="dp-card lw" aria-labelledby="words-title">
        <h2 id="words-title" class="lw__title">
          <dp-icon name="layers" [size]="18" />{{ i18n.t('passage.words') }} ({{ words().length }})
        </h2>
        <p class="lw__tip">{{ i18n.t('passage.wordsTip') }}</p>
        <ul class="lw__list">
          @for (w of words(); track w.id) {
            <li>
              @if (voice) {
                <button
                  type="button"
                  class="lw__play"
                  [attr.aria-label]="i18n.t('passage.hear', { word: full(w) })"
                  (click)="say(w)"
                >
                  <dp-icon name="volume" [size]="18" />
                </button>
              }
              <div>
                <p class="lw__word">
                  <strong lang="de" dir="ltr">{{ full(w) }}</strong>
                  @if (w.plural && w.article) {
                    <span class="lw__pl" lang="de" dir="ltr">die {{ w.plural }}</span>
                  }
                  <span class="lw__tr" dir="auto">{{ meaning(w) }}</span>
                </p>
                @if (w.exampleDe) {
                  <p class="lw__ex" lang="de" dir="ltr">{{ w.exampleDe }}</p>
                }
              </div>
            </li>
          }
        </ul>
      </section>
    }
  `,
  styles: `
    .lw { display: grid; gap: 12px; padding: 22px; }
    .lw__title { display: flex; align-items: center; gap: 8px; margin: 0; font-size: 1.1rem; }
    .lw p { margin: 0; }
    .lw__tip, .lw__pl { font-size: var(--text-small); color: var(--muted); }
    .lw__list { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(100%, 280px), 1fr)); gap: 14px 20px; margin: 0; padding: 0; list-style: none; }
    .lw__list li { display: flex; gap: 10px; align-items: flex-start; }
    .lw__word { display: flex; flex-wrap: wrap; gap: 2px 10px; align-items: baseline; }
    .lw__ex { font-size: var(--text-small); text-align: start; }
    .lw__play { flex: none; display: grid; place-items: center; width: 40px; height: 40px; border: 0; border-radius: 50%; background: var(--primary-soft); color: var(--primary); cursor: pointer; }
  `,
})
export class LessonWords {
  readonly lessonId = input.required<string>();
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(VocabularyApi);
  protected readonly words = signal<LessonWord[]>([]);
  protected readonly voice = canSpeak();

  constructor() {
    effect((onCleanup) => {
      const sub = this.api.lessonWords(this.lessonId()).subscribe({
        next: (w) => this.words.set(w),
        error: () => this.words.set([]),
      });
      onCleanup(() => {
        sub.unsubscribe();
        this.words.set([]);
      });
    });
  }

  protected full(w: LessonWord): string {
    return w.article ? `${w.article} ${w.german}` : w.german;
  }

  protected say(w: LessonWord): void {
    speakGerman(this.full(w));
  }

  protected meaning(w: LessonWord): string {
    const l = this.i18n.locale();
    if (l === 'ar' && w.translationAr) return w.translationAr;
    if (l === 'en' && w.translationEn) return w.translationEn;
    return w.translationFr;
  }
}
