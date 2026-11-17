import { ChangeDetectionStrategy, Component, computed, inject, input, signal } from '@angular/core';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import type { Resource } from '../../../core/api/models';
import { I18nService } from '../../../core/i18n/i18n.service';
import { Icon } from '../../../design-system/icon/icon';

/** Extracts a YouTube video id from common URL shapes; returns null if it is not one. */
export function youTubeId(url: string): string | null {
  try {
    const u = new URL(url);
    let id: string | null = null;
    if (u.hostname === 'youtu.be') id = u.pathname.slice(1);
    else if (/(^|\.)youtube(-nocookie)?\.com$/.test(u.hostname)) {
      id = u.searchParams.get('v') ?? u.pathname.match(/^\/(embed|shorts)\/([^/]+)/)?.[2] ?? null;
    }
    return id && /^[\w-]{11}$/.test(id) ? id : null;
  } catch {
    return null;
  }
}

export function vimeoId(url: string): string | null {
  try {
    const u = new URL(url);
    if (!/(^|\.)vimeo\.com$/.test(u.hostname)) return null;
    const id = u.pathname.match(/\/(\d{6,12})(\/|$)/)?.[1];
    return id ?? null;
  } catch {
    return null;
  }
}

/**
 * Lesson video/audio player. YouTube/Vimeo are embedded from privacy-friendly player domains
 * using a validated id only (never an arbitrary URL); other HTTPS files use native players.
 */
@Component({
  selector: 'dp-media-player',
  imports: [Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @let r = resource();
    <figure class="mp">
      @if (embedUrl(); as src) {
        <div class="mp__frame">
          <iframe
            [src]="src"
            [title]="r.title"
            loading="lazy"
            referrerpolicy="strict-origin-when-cross-origin"
            allow="encrypted-media; picture-in-picture; fullscreen"
            allowfullscreen
          ></iframe>
        </div>
      } @else if (r.type === 'VIDEO') {
        <div class="mp__frame">
          <video controls preload="metadata" playsinline [src]="r.url">
            {{ i18n.t('lesson.videoUnsupported') }}
          </video>
        </div>
      } @else if (r.type === 'AUDIO') {
        <audio controls preload="metadata" [src]="r.url" class="w-full"></audio>
      }
      <figcaption class="mp__caption">
        <dp-icon [name]="r.type === 'AUDIO' ? 'volume' : 'video'" [size]="16" />
        <span>{{ r.title }}</span>
        @if (r.durationSeconds) {
          <span class="dp-muted">· {{ minutes(r.durationSeconds) }}</span>
        }
      </figcaption>
      @if (r.transcript) {
        <button
          type="button"
          class="mp__toggle"
          (click)="showTranscript.set(!showTranscript())"
          [attr.aria-expanded]="showTranscript()"
        >
          <dp-icon name="file-text" [size]="16" />
          {{ i18n.t(showTranscript() ? 'lesson.hideTranscript' : 'lesson.showTranscript') }}
        </button>
        @if (showTranscript()) {
          <p class="mp__transcript" lang="de">{{ r.transcript }}</p>
        }
      }
    </figure>
  `,
  styles: `
    .mp {
      margin: 0;
      display: grid;
      gap: 10px;
    }
    .mp__frame {
      position: relative;
      aspect-ratio: 16 / 9;
      border-radius: var(--radius-lg);
      overflow: hidden;
      background: #000;
      box-shadow: var(--shadow-2);
    }
    .mp__frame iframe,
    .mp__frame video {
      position: absolute;
      inset: 0;
      width: 100%;
      height: 100%;
      border: 0;
    }
    .mp__caption {
      display: flex;
      align-items: center;
      gap: 8px;
      font-size: var(--text-small);
      font-weight: 600;
    }
    .mp__toggle {
      justify-self: start;
      display: inline-flex;
      align-items: center;
      gap: 6px;
      border: none;
      background: none;
      color: var(--primary);
      font: inherit;
      font-size: var(--text-small);
      font-weight: 600;
      cursor: pointer;
    }
    .mp__transcript {
      margin: 0;
      padding: 14px 16px;
      border-radius: var(--radius-md);
      background: var(--surface-2);
      white-space: pre-wrap;
      line-height: 1.7;
    }
  `,
})
export class MediaPlayer {
  readonly resource = input.required<Resource>();
  protected readonly i18n = inject(I18nService);
  private readonly sanitizer = inject(DomSanitizer);
  protected readonly showTranscript = signal(false);

  protected readonly embedUrl = computed<SafeResourceUrl | null>(() => {
    const url = this.resource().url;
    const yt = youTubeId(url);
    if (yt)
      return this.sanitizer.bypassSecurityTrustResourceUrl(
        `https://www.youtube-nocookie.com/embed/${yt}?rel=0`,
      );
    const vm = vimeoId(url);
    if (vm)
      return this.sanitizer.bypassSecurityTrustResourceUrl(
        `https://player.vimeo.com/video/${vm}?dnt=1`,
      );
    return null;
  });

  protected minutes(seconds: number): string {
    return this.i18n.t('common.minutes', { n: Math.max(1, Math.round(seconds / 60)) });
  }
}
