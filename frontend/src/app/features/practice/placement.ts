import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import type { Observable } from 'rxjs';
import { PlacementApi } from '../../core/api/ai-api';
import type { PlacementProgress, PlacementResult, PlacementSkill } from '../../core/api/ai-models';
import { I18nService } from '../../core/i18n/i18n.service';
import type { MessageKey } from '../../core/i18n/messages.fr';
import { Badge, LevelBadge } from '../../design-system/badge/badge';
import { Button } from '../../design-system/button/button';
import { Icon } from '../../design-system/icon/icon';
import { ProgressBar } from '../../design-system/progress/progress';
import { ToastService } from '../../design-system/toast/toast';
import { createLoader } from '../../shared/loader';
import { aiErrorMessage } from './ai-errors';
import { badgeLevel, defaultExplainLang } from './levels';

const SKILL_ORDER: PlacementSkill[] = ['GRAMMAR', 'VOCABULARY', 'READING', 'LISTENING', 'WRITING'];

/**
 * Adaptive placement test: one question per screen, "I don't know" without penalty pressure,
 * listening items read by the device's German voice, an optional AI-evaluated writing sample,
 * then a result with per-skill levels and a recommended starting point.
 */
@Component({
  selector: 'dp-placement',
  imports: [FormsModule, RouterLink, Badge, LevelBadge, Button, Icon, ProgressBar],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['../student/student.css', './practice.css'],
  templateUrl: './placement.html',
})
export class PlacementPage {
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(PlacementApi);
  private readonly toast = inject(ToastService);

  protected readonly overview = createLoader(() => this.api.overview());
  protected readonly progress = signal<PlacementProgress | null>(null);
  protected readonly result = signal<PlacementResult | null>(null);
  protected readonly busy = signal(false);
  protected readonly writing = signal('');
  protected readonly badge = badgeLevel;
  protected readonly canSpeak = typeof window !== 'undefined' && 'speechSynthesis' in window;
  protected readonly showTranscript = signal(false);

  protected readonly question = computed(() => this.progress()?.question ?? null);
  protected readonly skills = computed(() => {
    const r = this.result();
    if (!r) return [];
    return SKILL_ORDER.filter((s) => r.skills[s]).map((s) => ({ skill: s, level: r.skills[s]! }));
  });

  constructor() {
    inject(DestroyRef).onDestroy(() => {
      if (this.canSpeak) speechSynthesis.cancel();
    });
  }

  protected start(): void {
    this.run(this.api.start(), (p) => {
      this.result.set(null);
      this.progress.set(p);
    });
  }

  protected resume(p: PlacementProgress): void {
    this.result.set(null);
    this.progress.set(p);
  }

  protected choose(choice: number | null): void {
    const q = this.question();
    if (!q || this.busy()) return;
    if (this.canSpeak) speechSynthesis.cancel();
    this.showTranscript.set(false);
    this.run(this.api.answer(q.itemId, choice), (p) => this.progress.set(p));
  }

  protected submitWriting(): void {
    if (!this.writing().trim()) return;
    this.run(this.api.writing(this.writing().trim(), defaultExplainLang(this.i18n.locale())), (r) => this.done(r));
  }

  protected skipWriting(): void {
    this.run(this.api.finish(), (r) => this.done(r));
  }

  protected listen(text: string): void {
    if (!this.canSpeak) {
      this.showTranscript.set(true);
      return;
    }
    speechSynthesis.cancel();
    const u = new SpeechSynthesisUtterance(text);
    u.lang = 'de-DE';
    u.rate = 0.9;
    const voice = speechSynthesis.getVoices().find((v) => v.lang.toLowerCase().startsWith('de'));
    if (voice) u.voice = voice;
    else this.showTranscript.set(true); // no German voice installed: show the text instead
    speechSynthesis.speak(u);
  }

  protected skillKey(s: string): MessageKey {
    return ('skill.' + s) as MessageKey;
  }

  protected levelDesc(level: string): MessageKey {
    return ('landing.level.' + badgeLevel(level)) as MessageKey;
  }

  private done(r: PlacementResult): void {
    this.progress.set(null);
    this.result.set(r);
    this.writing.set('');
    this.overview.reload();
    queueMicrotask(() => document.getElementById('pl-result')?.focus());
  }

  private run<T>(call: Observable<T>, next: (v: T) => void): void {
    this.busy.set(true);
    call.subscribe({
      next: (v) => {
        this.busy.set(false);
        next(v);
      },
      error: (e: unknown) => {
        this.busy.set(false);
        this.toast.error(aiErrorMessage(e, this.i18n));
      },
    });
  }
}
