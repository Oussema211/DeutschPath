import { DOCUMENT } from '@angular/common';
import { Injectable, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { ProgressApi } from '../api/apis';
import type { StudyTime } from '../api/models';

/** Pages where time counts as studying. */
const STUDY_ROUTES = /^\/app\/(lessons|revision|practice|games|placement|tutor)(\/|\?|#|$)/;
const TICK_MS = 5_000;
const REPORT_SECONDS = 30;
/** Server limit for one report. */
const MAX_SLICE = 60;
/** No key, pointer, scroll or media activity for this long = the student is taking a break. */
const IDLE_MS = 2 * 60_000;
/** Embedded videos hide their activity from us: allow longer while the player has the focus. */
const IDLE_EMBED_MS = 10 * 60_000;
const ACTIVITY = ['pointerdown', 'pointermove', 'keydown', 'scroll', 'touchstart', 'timeupdate'] as const;

/**
 * Measures active study time and reports it in short slices. The server caps each slice by the real
 * elapsed time, so two open tabs never count double.
 */
@Injectable({ providedIn: 'root' })
export class StudyTimer {
  private readonly api = inject(ProgressApi);
  private readonly router = inject(Router);
  private readonly doc = inject(DOCUMENT);

  private readonly _time = signal<StudyTime | null>(null);
  /** Latest totals from the server; null until loaded (or when they cannot be loaded). */
  readonly time = this._time.asReadonly();
  /** Set during a live voice call, where the student talks without touching the page. */
  readonly inCall = signal(false);

  private timer: ReturnType<typeof setInterval> | null = null;
  private lastTick = 0;
  private lastActivity = 0;
  private pending = 0;
  private sending = false;
  private generation = 0;

  private readonly onActivity = () => (this.lastActivity = Date.now());
  private readonly onVisibility = () => {
    if (this.doc.visibilityState === 'hidden') {
      this.tick(true);
      this.report();
    } else {
      this.lastTick = this.lastActivity = Date.now();
    }
  };

  start(): void {
    if (this.timer) return;
    this.lastTick = this.lastActivity = Date.now();
    this.pending = 0;
    // Capture phase: media and inner-scroll events do not bubble.
    for (const e of ACTIVITY) this.doc.addEventListener(e, this.onActivity, { capture: true, passive: true });
    this.doc.addEventListener('visibilitychange', this.onVisibility);
    this.timer = setInterval(() => {
      this.tick();
      if (this.pending >= REPORT_SECONDS) this.report();
    }, TICK_MS);
    this.reload();
  }

  stop(): void {
    if (!this.timer) return;
    clearInterval(this.timer);
    this.timer = null;
    for (const e of ACTIVITY) this.doc.removeEventListener(e, this.onActivity, { capture: true });
    this.doc.removeEventListener('visibilitychange', this.onVisibility);
    // Answers that arrive later belong to the previous session (another student may sign in).
    this.generation++;
    this.sending = false;
    this.pending = 0;
    this._time.set(null);
  }

  reload(): void {
    const g = this.generation;
    this.api.studyTime().subscribe({
      next: (t) => g === this.generation && this._time.set(t),
      error: () => undefined,
    });
  }

  private tick(leaving = false): void {
    const now = Date.now();
    // A sleeping laptop or a throttled timer must not turn into study time.
    const elapsed = Math.min(now - this.lastTick, TICK_MS * 2) / 1000;
    this.lastTick = now;
    if (this.active(now, leaving)) this.pending += elapsed;
  }

  private active(now: number, leaving: boolean): boolean {
    if (!STUDY_ROUTES.test(this.router.url)) return false;
    if (this.inCall()) return true;
    if (!leaving && this.doc.visibilityState === 'hidden') return false;
    const limit = this.doc.activeElement?.tagName === 'IFRAME' ? IDLE_EMBED_MS : IDLE_MS;
    return now - this.lastActivity < limit;
  }

  private report(): void {
    const seconds = Math.min(MAX_SLICE, Math.floor(this.pending));
    if (this.sending || seconds < 1) return;
    const g = this.generation;
    this.sending = true;
    this.pending -= seconds;
    this.api.recordStudyTime(seconds).subscribe({
      next: (t) => {
        if (g !== this.generation) return;
        this.sending = false;
        this._time.set(t);
      },
      error: () => {
        if (g !== this.generation) return;
        this.sending = false;
        // Offline: keep at most one slice for the next try.
        this.pending = Math.min(MAX_SLICE, this.pending + seconds);
      },
    });
  }
}
