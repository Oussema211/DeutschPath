import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AiApi } from '../../core/api/ai-api';
import type { Cefr, ExplainLang, SpeakingFeedback, SpeakingTask } from '../../core/api/ai-models';
import { I18nService } from '../../core/i18n/i18n.service';
import type { MessageKey } from '../../core/i18n/messages.fr';
import { WavRecorder, toWav16k } from '../../core/voice/wav-recorder';
import { Badge, LevelBadge } from '../../design-system/badge/badge';
import { Button } from '../../design-system/button/button';
import { Icon } from '../../design-system/icon/icon';
import { ProgressRing } from '../../design-system/progress/progress';
import { ToastService } from '../../design-system/toast/toast';
import { createLoader } from '../../shared/loader';
import { aiErrorMessage } from './ai-errors';
import { badgeLevel, defaultExplainLang } from './levels';

const LEVELS: Cefr[] = ['A1', 'A2', 'B1', 'B2'];
const LANGS: ExplainLang[] = ['fr', 'en', 'ar', 'de'];

@Component({
  selector: 'dp-speaking',
  imports: [RouterLink, Badge, LevelBadge, Button, Icon, ProgressRing],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['../student/student.css', './practice.css'],
  templateUrl: './speaking.html',
})
export class SpeakingPage {
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(AiApi);
  private readonly toast = inject(ToastService);
  protected readonly recorder = inject(WavRecorder);

  protected readonly tasks = createLoader(() => this.api.speakingTasks());
  protected readonly status = createLoader(() => this.api.status());

  protected readonly levels = LEVELS;
  protected readonly langs = LANGS;
  protected readonly badge = badgeLevel;
  protected readonly supported = WavRecorder.supported();

  protected readonly levelFilter = signal<Cefr>('A1');
  protected readonly task = signal<SpeakingTask | null>(null);
  protected readonly lang = signal<ExplainLang>(defaultExplainLang(this.i18n.locale()));
  protected readonly wav = signal<Blob | null>(null);
  protected readonly playbackUrl = signal<string | null>(null);
  protected readonly preparing = signal(false);
  protected readonly sending = signal(false);
  protected readonly feedback = signal<SpeakingFeedback | null>(null);

  protected readonly visibleTasks = computed(() => (this.tasks.data() ?? []).filter((t) => t.level === this.levelFilter()));
  protected readonly available = computed(() => this.status.data()?.available ?? true);
  protected readonly maxSeconds = computed(() => this.status.data()?.maxRecordingSeconds ?? 60);
  protected readonly secondsLeft = computed(() => this.status.data()?.speakingSecondsLeft ?? null);

  constructor() {
    inject(DestroyRef).onDestroy(() => {
      this.recorder.cancel();
      this.revoke();
    });
  }

  protected choose(t: SpeakingTask): void {
    if (this.recorder.recording()) return;
    this.task.set(t);
    this.discard();
  }

  protected async record(): Promise<void> {
    this.discard();
    try {
      await this.recorder.start(this.maxSeconds(), () => void this.stop());
    } catch {
      this.toast.error(this.i18n.t('ai.error.mic'));
    }
  }

  protected async stop(): Promise<void> {
    const raw = await this.recorder.stop();
    this.preparing.set(true);
    try {
      const { wav } = await toWav16k(raw);
      this.wav.set(wav);
      this.revoke();
      this.playbackUrl.set(URL.createObjectURL(wav));
    } catch {
      this.toast.error(this.i18n.t('ai.error.audio'));
    } finally {
      this.preparing.set(false);
    }
  }

  protected send(): void {
    const t = this.task();
    const wav = this.wav();
    if (!t || !wav || this.sending()) return;
    this.sending.set(true);
    this.api.speakingFeedback(t.id, wav, this.lang()).subscribe({
      next: (f) => {
        this.sending.set(false);
        this.feedback.set(f);
        this.status.reload();
        queueMicrotask(() => document.getElementById('sp-result')?.focus());
      },
      error: (e: unknown) => {
        this.sending.set(false);
        this.toast.error(aiErrorMessage(e, this.i18n));
      },
    });
  }

  protected discard(): void {
    this.wav.set(null);
    this.feedback.set(null);
    this.revoke();
  }

  protected hint(t: SpeakingTask): string {
    const l = this.i18n.locale();
    return t.hint[l] ?? t.hint.fr;
  }

  protected modeKey(t: SpeakingTask): MessageKey {
    return ('speaking.mode.' + t.mode) as MessageKey;
  }

  protected qualityKey(f: SpeakingFeedback): MessageKey {
    return ('speaking.quality.' + f.audioQuality) as MessageKey;
  }

  protected langKey(l: ExplainLang): MessageKey {
    return ('ai.lang.' + l) as MessageKey;
  }

  private revoke(): void {
    const url = this.playbackUrl();
    if (url) URL.revokeObjectURL(url);
    this.playbackUrl.set(null);
  }
}
