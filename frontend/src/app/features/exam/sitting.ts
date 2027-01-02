import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, computed, inject, input, signal, viewChild } from '@angular/core';
import type { OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Observable, tap } from 'rxjs';
import { AiApi } from '../../core/api/ai-api';
import type { ExplainLang } from '../../core/api/ai-models';
import { toApiError } from '../../core/api/api-error';
import { MockExamApi } from '../../core/api/mock-exam-api';
import type { ExamBlock, ExamPart, ExamQuestion, ExamSitting } from '../../core/api/mock-exam-api';
import type { Passage } from '../../core/api/models';
import { I18nService } from '../../core/i18n/i18n.service';
import type { MessageKey } from '../../core/i18n/messages.fr';
import { WavRecorder, toWav16k } from '../../core/voice/wav-recorder';
import { Button } from '../../design-system/button/button';
import { Icon } from '../../design-system/icon/icon';
import { ProgressRing } from '../../design-system/progress/progress';
import { ToastService } from '../../design-system/toast/toast';
import { createLoader } from '../../shared/loader';
import { PageState } from '../../shared/page-state';
import { aiErrorMessage } from '../practice/ai-errors';
import { defaultExplainLang } from '../practice/levels';
import { PassageView } from '../student/lesson/passage-view';
import { SKILL_ICON } from './exams';
import { PartFeedback } from './part-feedback';

const SAVE_AFTER_MS = 1500;
const CRITERIA: MessageKey[] = ['mock.crit.task', 'mock.crit.structure', 'mock.crit.vocabulary', 'mock.crit.grammar'];

/** One module of a mock exam: working against the clock, then grading and the corrected result. */
@Component({
  selector: 'dp-sitting',
  imports: [FormsModule, RouterLink, Button, Icon, ProgressRing, PageState, PassageView, PartFeedback],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['../student/student.css', '../practice/practice.css', './exam.css'],
  templateUrl: './sitting.html',
})
export class SittingPage implements OnInit {
  readonly id = input.required<string>();

  protected readonly i18n = inject(I18nService);
  private readonly api = inject(MockExamApi);
  private readonly toast = inject(ToastService);
  protected readonly recorder = inject(WavRecorder);
  private readonly aiApi = inject(AiApi);
  private readonly ai = createLoader(() => this.aiApi.status(), { immediate: false });

  protected readonly page = createLoader(() => this.api.get(this.id()).pipe(tap((x) => this.opened(x))), { immediate: false });
  protected readonly s = computed(() => this.page.data());
  protected readonly answers = signal<Record<string, string>>({});
  protected readonly part = signal(0);
  protected readonly left = signal<number | null>(null);
  protected readonly confirming = signal(false);
  protected readonly busy = signal(false);
  protected readonly icons = SKILL_ICON;
  protected readonly criteria = CRITERIA;
  protected readonly marks = [0, 1, 2, 3, 4, 5];

  protected readonly running = computed(() => this.s()?.state === 'RUNNING');
  protected readonly current = computed<ExamPart | undefined>(() => this.s()?.parts[this.part()]);
  protected readonly objective = computed(() => ['LESEN', 'HOEREN'].includes(this.s()?.skill ?? ''));
  protected readonly speaking = computed(() => this.s()?.skill === 'SPRECHEN');
  protected readonly evaluation = computed(() => this.s()?.evaluations[String(this.part())]);
  protected readonly aiReady = computed(() => this.ai.data()?.available ?? true);
  protected readonly total = computed(() =>
    (this.s()?.parts ?? []).reduce((n, p) => n + (this.objective() ? (p.questions?.length ?? 0) : 1), 0),
  );
  protected readonly answered = computed(
    () => Object.entries(this.answers()).filter(([k, v]) => !k.startsWith('play-') && v.trim()).length,
  );
  protected readonly clock = computed(() => {
    const t = this.left() ?? 0;
    return `${Math.floor(t / 60)}:${String(t % 60).padStart(2, '0')}`;
  });

  // Listening
  private readonly player = viewChild<ElementRef<HTMLAudioElement>>('player');
  protected readonly playing = signal<string | null>(null);
  protected readonly played = signal(0);

  // Writing and speaking
  protected readonly lang = signal<ExplainLang>(defaultExplainLang(this.i18n.locale()));
  protected readonly selfOpen = signal(false);
  protected readonly selfScores = signal<number[]>([3, 3, 3, 3]);
  protected readonly model = signal<string[] | null>(null);
  protected readonly wav = signal<Blob | null>(null);
  protected readonly playback = signal<string | null>(null);
  protected readonly canRecord = WavRecorder.supported();

  private deadline = 0;
  private timer: ReturnType<typeof setInterval> | undefined;
  private saveTimer: ReturnType<typeof setTimeout> | undefined;
  private dirty = false;

  constructor() {
    inject(DestroyRef).onDestroy(() => {
      clearInterval(this.timer);
      if (this.dirty) this.save();
      this.recorder.cancel();
      this.clearRecording();
    });
  }

  ngOnInit(): void {
    this.page.reload();
    this.ai.reload();
  }

  // ------------------------------------------------------------------ clock and saving

  private opened(x: ExamSitting): void {
    this.answers.set({ ...x.answers });
    clearInterval(this.timer);
    this.left.set(x.secondsLeft ?? null);
    if (x.state !== 'RUNNING' || x.secondsLeft === undefined) return;
    this.deadline = Date.now() + x.secondsLeft * 1000;
    this.timer = setInterval(() => {
      const left = Math.max(0, Math.ceil((this.deadline - Date.now()) / 1000));
      this.left.set(left);
      if (left === 0) {
        clearInterval(this.timer);
        this.submit();
      }
    }, 500);
  }

  private show(x: ExamSitting): void {
    this.opened(x);
    this.page.set(x);
  }

  protected set(key: string, value: string): void {
    if (!this.running()) return;
    this.answers.update((a) => ({ ...a, [key]: value }));
    this.dirty = true;
    clearTimeout(this.saveTimer);
    this.saveTimer = setTimeout(() => this.save(), SAVE_AFTER_MS);
  }

  private save(): void {
    clearTimeout(this.saveTimer);
    this.dirty = false;
    this.api.save(this.id(), this.answers()).subscribe({
      error: (e: unknown) => {
        if (toApiError(e).code === 'TIME_OVER') this.page.reload();
        else this.dirty = true; // sent again with the next answer, or when handing in
      },
    });
  }

  protected askSubmit(): void {
    if (this.answered() < this.total()) this.confirming.set(true);
    else this.submit();
  }

  protected submit(): void {
    if (this.busy()) return;
    clearTimeout(this.saveTimer);
    this.confirming.set(false);
    this.busy.set(true);
    this.api.submit(this.id(), this.answers()).subscribe({
      next: (x) => {
        this.busy.set(false);
        this.dirty = false;
        this.player()?.nativeElement.pause();
        this.playing.set(null);
        this.part.set(0);
        this.show(x);
        window.scrollTo({ top: 0 });
      },
      error: () => {
        this.busy.set(false);
        this.toast.error(this.i18n.t('mock.submitFailed'));
      },
    });
  }

  protected go(part: number): void {
    if (this.recorder.recording()) return;
    this.part.set(part);
    this.selfOpen.set(false);
    this.selfScores.set([3, 3, 3, 3]);
    this.model.set(null);
    this.clearRecording();
  }

  // ------------------------------------------------------------------ questions

  protected questionsOf(p: ExamPart, block: number): { q: ExamQuestion; key: string; n: number }[] {
    const index = this.s()!.parts.indexOf(p);
    const before = this.s()!.parts.slice(0, index).reduce((n, x) => n + (x.questions?.length ?? 0), 0);
    return (p.questions ?? [])
      .map((q, i) => ({ q, key: `${index}-${i}`, n: before + i + 1 }))
      .filter((x) => x.q.block === block);
  }

  protected right(q: ExamQuestion, option: string): boolean {
    return q.answer === option;
  }

  protected wrong(q: ExamQuestion, key: string, option: string): boolean {
    return q.answer !== undefined && q.answer !== option && this.answers()[key] === option;
  }

  // ------------------------------------------------------------------ listening

  protected playsLeft(p: ExamPart, block: number): number {
    return Math.max(0, (p.plays ?? 0) - Number(this.answers()[`play-${this.part()}-${block}`] ?? 0));
  }

  /** Plays to the end without pause, like in the exam; the number of plays is saved. */
  protected play(p: ExamPart, block: number, b: ExamBlock): void {
    const el = this.player()?.nativeElement;
    if (!el || this.playing() || !b.audio || this.playsLeft(p, block) === 0) return;
    const key = `play-${this.part()}-${block}`;
    this.playing.set(key);
    this.played.set(0);
    el.src = b.audio;
    el.play().then(
      () => this.set(key, String(Number(this.answers()[key] ?? 0) + 1)),
      () => this.audioFailed(),
    );
  }

  protected progress(el: HTMLAudioElement): void {
    this.played.set(el.duration ? (el.currentTime / el.duration) * 100 : 0);
  }

  protected audioFailed(): void {
    if (!this.playing()) return;
    this.playing.set(null);
    this.toast.error(this.i18n.t('passage.audioError'));
  }

  protected transcript(b: ExamBlock): Passage {
    return { id: b.audio ?? b.title, kind: 'LISTENING', title: b.title, text: b.text ?? null, audioUrl: b.audio ?? null };
  }

  // ------------------------------------------------------------------ writing and speaking

  protected words(text: string | undefined): number {
    return text?.trim() ? text.trim().split(/\s+/).length : 0;
  }

  protected gradeWriting(): void {
    this.grade(this.api.gradeWriting(this.id(), this.part(), this.lang()), (x) => this.show(x));
  }

  protected async record(): Promise<void> {
    this.clearRecording();
    try {
      await this.recorder.start(this.current()!.seconds ?? 60, () => void this.stop());
    } catch {
      this.toast.error(this.i18n.t('ai.error.mic'));
    }
  }

  protected async stop(): Promise<void> {
    try {
      const { wav } = await toWav16k(await this.recorder.stop());
      this.wav.set(wav);
      this.playback.set(URL.createObjectURL(wav));
    } catch {
      this.toast.error(this.i18n.t('ai.error.audio'));
    }
  }

  protected gradeSpeaking(): void {
    const wav = this.wav();
    if (!wav) return;
    this.grade(this.api.gradeSpeaking(this.id(), this.part(), wav, this.lang()), (r) => {
      if (r.comment !== undefined) {
        this.toast.error(this.i18n.t(('speaking.quality.' + r.audioQuality) as MessageKey));
      } else {
        this.clearRecording();
        this.show(r.sitting);
      }
    });
  }

  protected openSelf(): void {
    this.selfOpen.set(true);
    const known = this.current()?.model;
    if (known) this.model.set(known);
    else this.api.model(this.id(), this.part()).subscribe({ next: (m) => this.model.set(m), error: () => this.selfOpen.set(false) });
  }

  protected mark(i: number, value: number): void {
    this.selfScores.update((s) => s.map((x, n) => (n === i ? Number(value) : x)));
  }

  protected gradeMyself(): void {
    this.grade(this.api.gradeMyself(this.id(), this.part(), this.selfScores()), (x) => {
      this.selfOpen.set(false);
      this.show(x);
    });
  }

  private grade<T>(call: Observable<T>, done: (value: T) => void): void {
    if (this.busy()) return;
    this.busy.set(true);
    call.subscribe({
      next: (v) => {
        this.busy.set(false);
        done(v);
        this.ai.reload();
      },
      error: (e: unknown) => {
        this.busy.set(false);
        this.toast.error(aiErrorMessage(e, this.i18n));
      },
    });
  }

  private clearRecording(): void {
    this.wav.set(null);
    const url = this.playback();
    if (url) URL.revokeObjectURL(url);
    this.playback.set(null);
  }
}
