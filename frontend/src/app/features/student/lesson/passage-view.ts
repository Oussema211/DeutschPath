import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  effect,
  inject,
  input,
  signal,
  viewChild,
} from '@angular/core';
import type { Passage } from '../../../core/api/models';
import { I18nService } from '../../../core/i18n/i18n.service';
import { Button } from '../../../design-system/button/button';
import { Icon } from '../../../design-system/icon/icon';

/** Listening clip (transcript on demand) or reading text shown above its questions. */
@Component({
  selector: 'dp-passage',
  imports: [Button, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @let p = passage();
    <section class="psg" [attr.aria-label]="p.title">
      <p class="psg__kind">
        <dp-icon [name]="p.kind === 'LISTENING' ? 'volume' : 'book-open'" [size]="16" />
        {{ i18n.t(p.kind === 'LISTENING' ? 'passage.listen' : 'passage.read') }}
      </p>
      <h3 class="psg__title" dir="auto">{{ p.title }}</h3>
      @if (p.kind === 'LISTENING' && p.audioUrl) {
        <audio
          #player
          class="psg__audio"
          controls
          preload="none"
          [src]="p.audioUrl"
          (error)="failed.set(true)"
          (play)="applyRate()"
          (loadeddata)="failed.set(false); applyRate()"
        ></audio>
        @if (failed()) {
          <p class="psg__error" role="alert">{{ i18n.t('passage.audioError') }}</p>
        }
        <div class="psg__row">
          <button
            dpButton
            type="button"
            variant="secondary"
            size="sm"
            [attr.aria-pressed]="slow()"
            (click)="toggleSlow()"
          >
            {{ i18n.t(slow() ? 'passage.normal' : 'passage.slow') }}
          </button>
          @if (p.text) {
            <button
              dpButton
              type="button"
              variant="ghost"
              size="sm"
              icon="eye"
              [attr.aria-expanded]="open()"
              (click)="open.set(!open())"
            >
              {{ i18n.t(open() ? 'passage.hideTranscript' : 'passage.transcript') }}
            </button>
          }
        </div>
        <p class="psg__tip">{{ i18n.t(p.text ? 'passage.listenTip' : 'passage.examTip') }}</p>
      }
      @if (p.text && (p.kind === 'READING' || open())) {
        <div class="psg__text" lang="de" dir="ltr">{{ p.text }}</div>
      }
    </section>
  `,
  styles: `
    .psg { display: grid; gap: 12px; padding: 18px; border-radius: var(--radius-md); background: var(--primary-soft); }
    .psg p, .psg h3 { margin: 0; }
    .psg__kind { display: flex; align-items: center; gap: 6px; font-size: var(--text-small); font-weight: 650; color: var(--primary); }
    .psg__title { font-size: 1.1rem; }
    .psg__audio { width: 100%; }
    .psg__row { display: flex; flex-wrap: wrap; gap: 8px; }
    .psg__tip { font-size: var(--text-small); color: var(--muted); }
    .psg__error { font-weight: 650; }
    .psg__text { white-space: pre-line; line-height: 1.7; max-width: 68ch; text-align: left; }
  `,
})
export class PassageView {
  readonly passage = input.required<Passage>();
  protected readonly i18n = inject(I18nService);
  protected readonly open = signal(false);
  protected readonly slow = signal(false);
  protected readonly failed = signal(false);
  private readonly player = viewChild<ElementRef<HTMLAudioElement>>('player');
  private shown: string | null = null;

  constructor() {
    // A new clip starts with its transcript closed; the same clip (next question) keeps its state.
    effect(() => {
      const id = this.passage().id;
      if (id === this.shown) return;
      this.shown = id;
      this.open.set(false);
      this.failed.set(false);
    });
  }

  protected toggleSlow(): void {
    this.slow.update((s) => !s);
    this.applyRate();
  }

  protected applyRate(): void {
    const el = this.player()?.nativeElement;
    if (el) el.playbackRate = this.slow() ? 0.75 : 1;
  }
}
