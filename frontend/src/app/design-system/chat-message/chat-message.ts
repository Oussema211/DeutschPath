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
  host: { '[class]': "'cm cm--' + role() + (tone() === 'dark' ? ' cm--dark' : '')" },
  template: `
    <div class="cm__bubble" [attr.dir]="baseDir()">
      @for (seg of segments(); track $index) {
        @if (seg.lang === 'de') {
          <span class="cm__de" [class.cm__de--short]="seg.text.length <= 28" lang="de" dir="ltr">{{
            seg.text
          }}</span>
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
      animation: dp-fade-up var(--dur-base) var(--ease-luxury) both;
    }
    :host(.cm--student) {
      justify-content: flex-end;
    }
    .cm__bubble {
      max-width: min(620px, 88%);
      padding: 14px 18px;
      border-radius: 20px;
      line-height: 1.7;
      white-space: pre-wrap;
      overflow-wrap: anywhere;
      box-shadow: var(--shadow-1);
      transition: box-shadow var(--dur-fast) var(--ease-out);
    }
    :host(.cm--teacher) .cm__bubble {
      background: var(--surface);
      border: 1px solid var(--line);
      border-start-start-radius: 6px;
    }
    :host(.cm--student) .cm__bubble {
      background: var(--grad-brand);
      color: #ffffff;
      border-start-end-radius: 6px;
      box-shadow: 0 8px 20px -10px rgb(91 91 246 / 0.75);
    }
    .cm__seg {
      unicode-bidi: isolate;
    }
    .cm__seg:lang(ar) {
      font-family: var(--font-arabic);
      font-size: 1.0625em;
      line-height: var(--leading-arabic);
    }
    .cm__de {
      unicode-bidi: isolate;
      font-family: var(--font-display);
      font-style: normal;
      font-weight: 650;
      padding: 1px 8px;
      margin: 0 2px;
      border-radius: 7px;
      color: color-mix(in srgb, var(--accent) 30%, var(--ink));
      background: color-mix(in srgb, var(--accent) 24%, transparent);
      box-decoration-break: clone;
      -webkit-box-decoration-break: clone;
      box-shadow: 0 1px 2px rgb(0 0 0 / 0.04);
    }
    .cm__de--short {
      white-space: nowrap;
    }
    :host(.cm--dark) .cm__bubble {
      max-width: 100%;
      background: rgb(255 255 255 / 0.08);
      border-color: rgb(255 255 255 / 0.14);
      color: #ffffff;
      box-shadow: none;
      font-size: 1.0625rem;
    }
    :host(.cm--dark) .cm__de {
      color: #ffd98a;
      background: rgb(255 190 77 / 0.16);
    }
    :host(.cm--student) .cm__de {
      background: rgb(255 255 255 / 0.22);
      color: #fff;
    }
  `,
})
export class ChatMessage {
  readonly role = input.required<ChatRole>();
  readonly text = input.required<string>();
  /** Language of the unmarked parts of the message. */
  readonly lang = input<SegmentLang>('ar');
  /** 'dark': for dark surfaces such as the live voice screen. */
  readonly tone = input<'default' | 'dark'>('default');

  protected readonly segments = computed(() => parseSegments(this.text(), this.lang()));
  protected readonly baseDir = computed(() => (this.lang() === 'ar' ? 'rtl' : 'ltr'));
}
