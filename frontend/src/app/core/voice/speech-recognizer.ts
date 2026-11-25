/** Minimal typing of the Web Speech recognition API (Chrome, Edge, Safari; not Firefox). */
interface RecognitionResultEvent {
  resultIndex: number;
  results: ArrayLike<{ isFinal: boolean; 0: { transcript: string } }>;
}
interface RecognitionLike {
  lang: string;
  continuous: boolean;
  interimResults: boolean;
  maxAlternatives: number;
  onresult: ((e: RecognitionResultEvent) => void) | null;
  onerror: ((e: { error: string }) => void) | null;
  onend: (() => void) | null;
  onspeechstart: (() => void) | null;
  start(): void;
  stop(): void;
  abort(): void;
}
type RecognitionCtor = new () => RecognitionLike;

function ctor(): RecognitionCtor | null {
  if (typeof window === 'undefined') return null;
  const w = window as unknown as { SpeechRecognition?: RecognitionCtor; webkitSpeechRecognition?: RecognitionCtor };
  return w.SpeechRecognition ?? w.webkitSpeechRecognition ?? null;
}

export interface RecognitionHandlers {
  /** Live transcript of the current utterance (final part + interim guess). */
  onTranscript(text: string): void;
  /** The utterance ended (pause detected). `text` may be empty when nothing was understood. */
  onUtterance(text: string): void;
  onError(code: 'not-allowed' | 'no-speech' | 'network' | 'other'): void;
}

/**
 * One utterance at a time: the browser's own end-of-speech detection decides when the student has
 * finished talking, which keeps turn-taking natural without a custom voice-activity detector.
 */
export class SpeechRecognizer {
  static readonly supported = ctor() !== null;
  private rec: RecognitionLike | null = null;

  start(lang: string, h: RecognitionHandlers): void {
    this.abort();
    const Ctor = ctor();
    if (!Ctor) return h.onError('other');
    const rec = new Ctor();
    rec.lang = lang;
    rec.continuous = false;
    rec.interimResults = true;
    rec.maxAlternatives = 1;
    let finalText = '';
    let failed = false;
    rec.onresult = (e) => {
      let interim = '';
      finalText = '';
      for (let i = 0; i < e.results.length; i++) {
        const r = e.results[i];
        if (r.isFinal) finalText += r[0].transcript;
        else interim += r[0].transcript;
      }
      h.onTranscript((finalText + ' ' + interim).trim());
    };
    rec.onerror = (e) => {
      if (e.error === 'aborted') return;
      failed = true;
      h.onError(
        e.error === 'not-allowed' || e.error === 'service-not-allowed'
          ? 'not-allowed'
          : e.error === 'no-speech'
            ? 'no-speech'
            : e.error === 'network'
              ? 'network'
              : 'other',
      );
    };
    rec.onend = () => {
      if (this.rec !== rec) return;
      this.rec = null;
      if (!failed) h.onUtterance(finalText.trim());
    };
    this.rec = rec;
    try {
      rec.start();
    } catch {
      this.rec = null;
      h.onError('other');
    }
  }

  /** Stop listening and deliver what was heard so far. */
  stop(): void {
    this.rec?.stop();
  }

  /** Stop listening and discard. */
  abort(): void {
    const r = this.rec;
    this.rec = null;
    r?.abort();
  }

  get active(): boolean {
    return this.rec !== null;
  }
}
