import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthService } from '../../core/auth/auth.service';
import type { Locale } from '../../core/i18n/i18n.service';
import { safeStorage } from '../../core/storage/safe-storage';
import { pickVoice } from '../../core/voice/voice-speaker';

export type GameId = 'articles' | 'memory' | 'listen' | 'blitz' | 'scramble';

export interface GameWord {
  id: string;
  german: string;
  article: 'der' | 'die' | 'das' | null;
  plural: string | null;
  partOfSpeech: string;
  translationFr: string;
  translationAr: string | null;
  translationEn: string | null;
  exampleDe: string | null;
  cefrLevel: string;
  mine: boolean;
}

@Injectable({ providedIn: 'root' })
export class GamesApi {
  private readonly http = inject(HttpClient);

  /** A shuffled pool: the student's own words first, then words up to their level. */
  words(kind: 'all' | 'nouns', limit = 40): Observable<GameWord[]> {
    return this.http.get<GameWord[]>(`${environment.apiBaseUrl}/games/words`, {
      params: { kind, limit: String(limit) },
    });
  }
}

/** Best score per game, remembered on this device for the signed-in student. */
@Injectable({ providedIn: 'root' })
export class BestScores {
  private readonly auth = inject(AuthService);

  private key(): string {
    return `dp.games.best.${this.auth.user()?.id ?? 'anon'}`;
  }

  private all(): Partial<Record<GameId, number>> {
    try {
      return JSON.parse(safeStorage.get(this.key()) ?? '{}') as Partial<Record<GameId, number>>;
    } catch {
      return {};
    }
  }

  get(game: GameId): number {
    return this.all()[game] ?? 0;
  }

  total(): number {
    const all = this.all();
    return Object.values(all).reduce((acc: number, val) => acc + (val ?? 0), 0);
  }

  /** Saves the score when it beats the record; returns true for a new record. */
  submit(game: GameId, score: number): boolean {
    const all = this.all();
    if (score <= (all[game] ?? 0)) return false;
    all[game] = score;
    safeStorage.set(this.key(), JSON.stringify(all));
    return true;
  }
}

export function shuffle<T>(items: readonly T[]): T[] {
  const a = [...items];
  for (let i = a.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [a[i], a[j]] = [a[j], a[i]];
  }
  return a;
}

/** The word's meaning in the interface language (French when a translation is missing). */
export function meaning(w: GameWord, locale: Locale): string {
  if (locale === 'ar' && w.translationAr) return w.translationAr;
  if (locale === 'en' && w.translationEn) return w.translationEn;
  return w.translationFr;
}

/** "die Schule" for nouns, the bare word otherwise. */
export function withArticle(w: GameWord): string {
  return w.article ? `${w.article} ${w.german}` : w.german;
}

export function canSpeak(): boolean {
  return typeof window !== 'undefined' && 'speechSynthesis' in window;
}

/** Speaks German with the best installed German voice, slightly slowed down for learners. */
export function speakGerman(text: string, rate = 0.85): void {
  if (!canSpeak()) return;
  speechSynthesis.cancel();
  const u = new SpeechSynthesisUtterance(text);
  const v = pickVoice('de');
  if (v) u.voice = v;
  u.lang = v?.lang ?? 'de-DE';
  u.rate = rate;
  speechSynthesis.speak(u);
}

/** Synthesizes playful game sound effects using Web Audio API (0 audio files needed). */
export function playSfx(type: 'correct' | 'wrong' | 'combo' | 'win' | 'flip' | 'click'): void {
  if (typeof window === 'undefined') return;
  try {
    const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
    if (!AudioCtx) return;
    const ctx = new AudioCtx();
    if (ctx.state === 'suspended') void ctx.resume();
    const now = ctx.currentTime;

    if (type === 'correct') {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = 'sine';
      osc.frequency.setValueAtTime(523.25, now); // C5
      osc.frequency.exponentialRampToValueAtTime(659.25, now + 0.07); // E5
      osc.frequency.exponentialRampToValueAtTime(783.99, now + 0.14); // G5
      gain.gain.setValueAtTime(0.14, now);
      gain.gain.exponentialRampToValueAtTime(0.001, now + 0.25);
      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start(now);
      osc.stop(now + 0.26);
    } else if (type === 'wrong') {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = 'triangle';
      osc.frequency.setValueAtTime(220, now); // A3
      osc.frequency.linearRampToValueAtTime(164.81, now + 0.16); // E3
      gain.gain.setValueAtTime(0.12, now);
      gain.gain.exponentialRampToValueAtTime(0.001, now + 0.22);
      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start(now);
      osc.stop(now + 0.23);
    } else if (type === 'combo') {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = 'triangle';
      osc.frequency.setValueAtTime(587.33, now); // D5
      osc.frequency.exponentialRampToValueAtTime(880, now + 0.08); // A5
      osc.frequency.exponentialRampToValueAtTime(1174.66, now + 0.18); // D6
      gain.gain.setValueAtTime(0.16, now);
      gain.gain.exponentialRampToValueAtTime(0.001, now + 0.3);
      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start(now);
      osc.stop(now + 0.32);
    } else if (type === 'win') {
      const notes = [523.25, 659.25, 783.99, 1046.5];
      notes.forEach((freq, i) => {
        const o = ctx.createOscillator();
        const g = ctx.createGain();
        o.type = 'sine';
        o.frequency.value = freq;
        const t = now + i * 0.08;
        g.gain.setValueAtTime(0.12, t);
        g.gain.exponentialRampToValueAtTime(0.001, t + 0.22);
        o.connect(g);
        g.connect(ctx.destination);
        o.start(t);
        o.stop(t + 0.24);
      });
    } else if (type === 'flip') {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = 'sine';
      osc.frequency.setValueAtTime(440, now);
      osc.frequency.exponentialRampToValueAtTime(660, now + 0.04);
      gain.gain.setValueAtTime(0.06, now);
      gain.gain.exponentialRampToValueAtTime(0.001, now + 0.07);
      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start(now);
      osc.stop(now + 0.08);
    }
  } catch {
    // Web Audio blocked or not supported
  }
}

/** Lenient comparison for typed answers: case, surrounding spaces and a leading article ignored. */
export function sameWord(typed: string, w: GameWord): boolean {
  const norm = (s: string) => s.trim().replace(/\s+/g, ' ').toLowerCase();
  const t = norm(typed).replace(/^(der|die|das)\s+/, '');
  return t === norm(w.german);
}
