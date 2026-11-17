import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

export type SegmentLang = 'de' | 'ar' | 'fr' | 'en';

export interface MessageSegment {
  lang: SegmentLang;
  text: string;
}

export type ChatRole = 'teacher' | 'student';

/**
 * Parses tutor text where German is wrapped in ⟦…⟧ (the server's output contract),
 * e.g. "الفعل ⟦aufstehen⟧ ينقسم". Unmarked text gets `fallbackLang`.
 */
export function parseSegments(text: string, fallbackLang: SegmentLang): MessageSegment[] {
  const segments: MessageSegment[] = [];
  const re = /⟦([^⟧]+)⟧/g;
  let last = 0;
  for (let m = re.exec(text); m; m = re.exec(text)) {
    if (m.index > last) segments.push({ lang: fallbackLang, text: text.slice(last, m.index) });
    segments.push({ lang: 'de', text: m[1] });
    last = m.index + m[0].length;
  }
  if (last < text.length) segments.push({ lang: fallbackLang, text: text.slice(last) });
  return segments;
}

/**
 * Chat bubble with correct bidirectional rendering: each language segment is isolated
 * (<bdi>-like) with its own lang/dir, so German stays LTR inside Derja (RTL) sentences.
 */
@Component({
  selector: 'dp-chat-message',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '[class]': "'cm cm--' + role()" },
  template: `
    <div class="cm__bubble" [attr.dir]="baseDir()">
      @for (seg of segments(); track $index) {
        @if (seg.lang === 'de') {
          <span class="cm__de" lang="de" dir="ltr">{{ seg.text }}</span>
        } @else {
          <span [attr.lang]="seg.lang" dir="auto" class="cm__seg">{{ seg.text }}</span>
        }
      }
    </div>
  `,
  styles: `
    :host {
      display: flex;
      max-width: 100%;
    }
    :host(.cm--student) {
      justify-content: flex-end;
    }
    .cm__bubble {
      max-width: min(620px, 88%);
      padding: 12px 16px;
      border-radius: 18px;
      line-height: 1.7;
      white-space: pre-wrap;
      overflow-wrap: anywhere;
    }
    :host(.cm--teacher) .cm__bubble {
      background: var(--surface);
      border: 1px solid var(--line);
      border-start-start-radius: 6px;
    }
    :host(.cm--student) .cm__bubble {
      background: var(--primary);
      color: var(--primary-ink);
      border-start-end-radius: 6px;
    }
    .cm__seg {
      unicode-bidi: isolate;
    }
    .cm__seg:lang(ar) {
      font-family: var(--font-arabic);
      font-size: 1.0625em;
    }
    .cm__de {
      unicode-bidi: isolate;
      font-family: var(--font-display);
      font-style: italic;
      font-weight: 600;
      padding: 0 4px;
      border-radius: 4px;
      background: color-mix(in srgb, var(--accent) 22%, transparent);
    }
    :host(.cm--student) .cm__de {
      background: rgb(255 255 255 / 0.18);
    }
  `,
})
export class ChatMessage {
  readonly role = input.required<ChatRole>();
  readonly text = input.required<string>();
  /** Language of the unmarked parts of the message. */
  readonly lang = input<SegmentLang>('ar');

  protected readonly segments = computed(() => parseSegments(this.text(), this.lang()));
  protected readonly baseDir = computed(() => (this.lang() === 'ar' ? 'rtl' : 'ltr'));
}
