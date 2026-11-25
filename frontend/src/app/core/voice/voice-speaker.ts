import { Injectable, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { TutorApi } from '../api/apis';
import { parseSegments, type SegmentLang } from '../../design-system/chat-message/chat-message';

type Mode = 'server' | 'browser';

interface Item {
  text: string;
  /** Server mode: audio fetched as soon as the sentence is queued (prefetch while earlier ones play). */
  audio?: Promise<Blob | null>;
}

const ARABIC = /[؀-ۿ]/;

/**
 * Speaks the teacher's replies sentence by sentence.
 * - server: MP3 from the configured provider (ElevenLabs / OpenAI), prefetched, with a real level meter;
 *   any failure for a sentence falls back to the browser voice so the student is never left in silence.
 * - browser: Web Speech synthesis; ⟦German⟧ segments use a German voice, the rest an Arabic (Tunisian
 *   when installed, e.g. Edge's neural ar-TN voices) or French voice.
 */
@Injectable({ providedIn: 'root' })
export class VoiceSpeaker {
  private readonly api = inject(TutorApi);

  /** True while audio is playing or queued. */
  readonly speaking = signal(false);
  /** 0..1 loudness of what is being spoken, for visualisation. */
  readonly level = signal(0);
  /** Sentence currently being spoken (subtitle). */
  readonly current = signal('');

  private mode: Mode = 'browser';
  private queue: Item[] = [];
  private running = false;
  private generation = 0;
  private audio: HTMLAudioElement | null = null;
  private ctx: AudioContext | null = null;
  private analyser: AnalyserNode | null = null;
  private raf = 0;
  private idleResolvers: (() => void)[] = [];

  setMode(provider: string | undefined): void {
    this.mode = provider && provider !== 'browser' ? 'server' : 'browser';
  }

  /** Must be called from a user gesture once (autoplay policy), e.g. when voice mode starts. */
  unlock(): void {
    try {
      this.ctx ??= new AudioContext();
      void this.ctx.resume();
    } catch {
      /* no Web Audio: level meter falls back to a synthetic pulse */
    }
    if ('speechSynthesis' in window) speechSynthesis.getVoices(); // warms the voice list
  }

  enqueue(text: string): void {
    const clean = text.trim();
    if (!clean || !/[\p{L}\p{N}]/u.test(clean)) return;
    const item: Item = { text: clean };
    if (this.mode === 'server') {
      item.audio = firstValueFrom(this.api.speech(clean)).catch(() => null);
    }
    this.queue.push(item);
    this.speaking.set(true);
    if (!this.running) void this.run(this.generation);
  }

  /** Speak a whole message (replay button): sentence by sentence. */
  speakText(text: string): void {
    this.stop();
    for (const s of text.split(/(?<=[.!?؟…])\s+|\n+/)) this.enqueue(s);
  }

  /** Resolves when everything queued has been spoken (or stop() was called). */
  whenIdle(): Promise<void> {
    if (!this.speaking()) return Promise.resolve();
    return new Promise((r) => this.idleResolvers.push(r));
  }

  stop(): void {
    this.generation++;
    this.queue = [];
    this.audio?.pause();
    this.audio = null;
    if ('speechSynthesis' in window) speechSynthesis.cancel();
    this.running = false;
    this.finish();
  }

  // ---------------------------------------------------------------- internals

  private async run(gen: number): Promise<void> {
    this.running = true;
    while (this.queue.length && gen === this.generation) {
      const item = this.queue.shift()!;
      this.current.set(item.text);
      const blob = item.audio ? await item.audio : null;
      if (gen !== this.generation) return;
      if (blob && blob.size > 0) await this.playBlob(blob, gen);
      else await this.speakBrowser(item.text, gen);
    }
    if (gen === this.generation) {
      this.running = false;
      this.finish();
    }
  }

  private finish(): void {
    cancelAnimationFrame(this.raf);
    this.level.set(0);
    this.current.set('');
    this.speaking.set(false);
    const r = this.idleResolvers;
    this.idleResolvers = [];
    r.forEach((f) => f());
  }

  private playBlob(blob: Blob, gen: number): Promise<void> {
    return new Promise((resolve) => {
      const url = URL.createObjectURL(blob);
      const audio = new Audio(url);
      this.audio = audio;
      const done = () => {
        URL.revokeObjectURL(url);
        cancelAnimationFrame(this.raf);
        this.level.set(0);
        resolve();
      };
      audio.onended = done;
      audio.onerror = done;
      audio.onpause = () => gen !== this.generation && done();
      try {
        if (this.ctx) {
          const src = this.ctx.createMediaElementSource(audio);
          this.analyser ??= this.ctx.createAnalyser();
          this.analyser.fftSize = 256;
          src.connect(this.analyser);
          this.analyser.connect(this.ctx.destination);
          this.meter();
        }
      } catch {
        this.pulse();
      }
      audio.play().catch(done);
    });
  }

  private meter(): void {
    const a = this.analyser;
    if (!a) return;
    const data = new Uint8Array(a.frequencyBinCount);
    const tick = () => {
      a.getByteTimeDomainData(data);
      let sum = 0;
      for (const v of data) sum += (v - 128) * (v - 128);
      const rms = Math.sqrt(sum / data.length) / 128;
      this.level.set(Math.min(1, rms * 3.2));
      this.raf = requestAnimationFrame(tick);
    };
    cancelAnimationFrame(this.raf);
    this.raf = requestAnimationFrame(tick);
  }

  /** Synthetic level for browser speech (no access to its audio). */
  private pulse(): void {
    const start = performance.now();
    const tick = (t: number) => {
      const x = (t - start) / 1000;
      this.level.set(0.35 + 0.25 * Math.abs(Math.sin(x * 7.3)) + 0.15 * Math.abs(Math.sin(x * 13.1)));
      this.raf = requestAnimationFrame(tick);
    };
    cancelAnimationFrame(this.raf);
    this.raf = requestAnimationFrame(tick);
  }

  private async speakBrowser(text: string, gen: number): Promise<void> {
    if (!('speechSynthesis' in window)) return;
    const base: SegmentLang = ARABIC.test(text.replace(/⟦[^⟧]*⟧/g, '')) ? 'ar' : 'fr';
    const segments = parseSegments(text, base).filter((s) => /[\p{L}\p{N}]/u.test(s.text));
    this.pulse();
    for (const seg of segments) {
      if (gen !== this.generation) return;
      await new Promise<void>((resolve) => {
        const u = new SpeechSynthesisUtterance(seg.text.trim());
        const voice = pickVoice(seg.lang);
        u.lang = voice?.lang ?? LANG_TAG[seg.lang];
        if (voice) u.voice = voice;
        u.rate = seg.lang === 'de' ? 0.92 : 1;
        u.onend = () => resolve();
        u.onerror = () => resolve();
        speechSynthesis.speak(u);
      });
    }
    cancelAnimationFrame(this.raf);
    this.level.set(0);
  }
}

const LANG_TAG: Record<SegmentLang, string> = { de: 'de-DE', ar: 'ar-TN', fr: 'fr-FR', en: 'en-US' };
const PREFERRED: Record<SegmentLang, string[]> = {
  de: ['de-DE', 'de-AT', 'de'],
  ar: ['ar-TN', 'ar-DZ', 'ar-MA', 'ar-SA', 'ar-EG', 'ar'],
  fr: ['fr-FR', 'fr'],
  en: ['en-US', 'en'],
};

/** Best installed voice: language preference first, then neural/online voices over legacy ones. */
export function pickVoice(lang: SegmentLang): SpeechSynthesisVoice | null {
  if (typeof speechSynthesis === 'undefined') return null;
  const voices = speechSynthesis.getVoices();
  const quality = (v: SpeechSynthesisVoice) =>
    (/natural|neural|online/i.test(v.name) ? 3 : 0) + (/google/i.test(v.name) ? 2 : 0) + (v.localService ? 0 : 1);
  for (const tag of PREFERRED[lang]) {
    const matches = voices.filter((v) => v.lang.replace('_', '-').toLowerCase().startsWith(tag.toLowerCase()));
    if (matches.length) return matches.sort((a, b) => quality(b) - quality(a))[0];
  }
  return null;
}
