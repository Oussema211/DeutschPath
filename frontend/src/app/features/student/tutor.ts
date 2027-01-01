import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  computed,
  effect,
  inject,
  input,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { Router } from '@angular/router';
import { Subscription, firstValueFrom, forkJoin, map } from 'rxjs';
import { ProfileApi, TutorApi } from '../../core/api/apis';
import { toApiError } from '../../core/api/api-error';
import type {
  TutorConversation,
  TutorExchange,
  TutorMessage,
  TutorStatus,
} from '../../core/api/models';
import { I18nService } from '../../core/i18n/i18n.service';
import type { MessageKey } from '../../core/i18n/messages.fr';
import { safeStorage } from '../../core/storage/safe-storage';
import { StudyTimer } from '../../core/study/study-timer';
import { LiveCall, type LiveEndReason } from '../../core/voice/live-call';
import { MicLevel } from '../../core/voice/mic-level';
import { SentenceChunker } from '../../core/voice/sentence-chunker';
import { SpeechRecognizer } from '../../core/voice/speech-recognizer';
import { VoiceSpeaker } from '../../core/voice/voice-speaker';
import { Button } from '../../design-system/button/button';
import { ChatMessage, type SegmentLang } from '../../design-system/chat-message/chat-message';
import { EmptyState } from '../../design-system/empty-state/empty-state';
import { Icon } from '../../design-system/icon/icon';
import { ToastService } from '../../design-system/toast/toast';
import { RelativeTimePipe } from '../../shared/formatting';
import { createLoader } from '../../shared/loader';
import { PageState } from '../../shared/page-state';

interface TutorBootstrap {
  status: TutorStatus;
  conversations: TutorConversation[];
  derjaScript: 'ARABIC' | 'LATIN';
}

/** idle: voice mode closed · paused: open, waiting for a tap. */
export type VoiceState = 'idle' | 'paused' | 'listening' | 'thinking' | 'speaking';
export type VoiceLang = 'ar-TN' | 'fr-FR' | 'de-DE';

const VOICE_LANG_KEY = 'dp.voiceLang';
const ARABIC = /[؀-ۿ]/;

@Component({
  selector: 'dp-tutor',
  imports: [Button, ChatMessage, EmptyState, Icon, RelativeTimePipe, PageState],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './tutor.html',
  styleUrls: ['./student.css', './tutor.css'],
})
export class TutorPage {
  /** Selected conversation id (?c=…). */
  readonly c = input<string | undefined>(undefined);
  /** ?voice=1 opens voice mode directly (dashboard entry point). */
  readonly voice = input<string | undefined>(undefined);

  protected readonly i18n = inject(I18nService);
  private readonly api = inject(TutorApi);
  private readonly profile = inject(ProfileApi);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);
  protected readonly speaker = inject(VoiceSpeaker);
  protected readonly mic = inject(MicLevel);

  protected readonly boot = createLoader<TutorBootstrap>(() =>
    forkJoin({
      status: this.api.status(),
      conversations: this.api.conversations(),
      profile: this.profile.get(),
    }).pipe(
      map(({ status, conversations, profile }) => ({
        status,
        conversations,
        derjaScript: profile.derjaScript,
      })),
    ),
  );

  protected readonly status = signal<TutorStatus | null>(null);
  protected readonly conversations = signal<TutorConversation[]>([]);
  protected readonly messages = signal<TutorMessage[]>([]);
  protected readonly loadingMessages = signal(false);
  protected readonly draft = signal('');
  protected readonly sending = signal(false);
  protected readonly pending = signal<string | null>(null);
  /** The teacher's reply while it is being streamed (null when no reply is in flight). */
  protected readonly streamText = signal<string | null>(null);
  protected readonly confirmDelete = signal(false);
  protected readonly script = signal<'ARABIC' | 'LATIN'>('ARABIC');

  // ---- voice
  protected readonly recognitionSupported = SpeechRecognizer.supported;
  protected readonly voiceState = signal<VoiceState>('idle');
  protected readonly transcript = signal('');
  protected readonly voiceError = signal<MessageKey | null>(null);
  protected readonly voiceLang = signal<VoiceLang>(
    (safeStorage.get(VOICE_LANG_KEY) as VoiceLang | null) ?? 'ar-TN',
  );
  protected readonly dictating = signal(false);
  protected readonly replayId = signal<string | null>(null);
  protected readonly voiceLangs: { id: VoiceLang; key: MessageKey }[] = [
    { id: 'ar-TN', key: 'tutor.voice.lang.ar' },
    { id: 'fr-FR', key: 'tutor.voice.lang.fr' },
    { id: 'de-DE', key: 'tutor.voice.lang.de' },
  ];
  private readonly recognizer = new SpeechRecognizer();
  private streamSub: Subscription | null = null;
  /** Set when the student interrupts: the rest of the current reply is not spoken. */
  private silenced = false;
  private silentTurns = 0;
  private autoVoiceDone = false;
  /** The running real-time call (Gemini Live), when live voice is used. */
  protected readonly liveCall = signal<LiveCall | null>(null);
  private liveSessionId: string | null = null;
  private liveConversationId: string | null = null;
  /** Set when live failed this session: voice mode uses the classic pipeline instead. */
  private readonly liveBroken = signal(false);

  protected readonly maxChars = 1500;
  protected readonly current = computed(
    () => this.conversations().find((x) => x.id === this.c()) ?? null,
  );
  protected readonly available = computed(() => !!this.status()?.available);
  protected readonly remaining = computed(() => this.status()?.remainingToday ?? 0);
  protected readonly canSend = computed(
    () =>
      this.available() &&
      !!this.c() &&
      !this.sending() &&
      this.draft().trim().length > 0 &&
      this.draft().length <= this.maxChars &&
      this.remaining() > 0,
  );
  protected readonly voiceOpen = computed(() => this.voiceState() !== 'idle');
  protected readonly liveAvailable = computed(() => {
    const l = this.status()?.live;
    return !!l?.available && l.secondsLeftToday >= 30 && !this.liveBroken();
  });
  /** Voice mode can start: live minutes left, or classic voice with text messages left. */
  protected readonly canVoice = computed(
    () => this.available() && (this.liveAvailable() || this.remaining() > 0),
  );
  protected readonly liveTimeLeft = computed(() => {
    const call = this.liveCall();
    if (!call) return '';
    const s = call.secondsLeft();
    return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
  });
  protected readonly hdVoice = computed(() => {
    const v = this.status()?.voice;
    return !!v && v !== 'browser';
  });
  /** Loudness driving the orb: the student's mic while listening, the voice while speaking. */
  protected readonly orbLevel = computed(() => {
    const call = this.liveCall();
    if (call) return call.level();
    const s = this.voiceState();
    if (s === 'listening') return this.mic.level();
    if (s === 'speaking') return this.speaker.level();
    return 0;
  });
  protected readonly voiceStatusKey = computed<MessageKey>(() => {
    if (this.liveCall()?.state() === 'connecting') return 'tutor.live.connecting';
    switch (this.voiceState()) {
      case 'listening':
        return 'tutor.voice.listening';
      case 'thinking':
        return 'tutor.voice.thinking';
      case 'speaking':
        return 'tutor.voice.speaking';
      default:
        return 'tutor.voice.paused';
    }
  });

  private readonly thread = viewChild<ElementRef<HTMLElement>>('thread');

  constructor() {
    // A call needs no clicks: keep counting study time while it lasts.
    const studyTimer = inject(StudyTimer);
    effect(() => studyTimer.inCall.set(!!this.liveCall()));
    effect(() => {
      const d = this.boot.data();
      if (!d) return;
      this.status.set(d.status);
      this.conversations.set(d.conversations);
      this.script.set(d.derjaScript);
      this.speaker.setMode(d.status.voice);
      // Entry from the dashboard: open voice mode once the tutor is known to be available.
      if (this.voice() && !this.autoVoiceDone && d.status.available) {
        this.autoVoiceDone = true;
        untracked(() => void this.startVoice());
      }
    });
    effect(() => {
      const id = this.c();
      this.confirmDelete.set(false);
      if (id) untracked(() => this.loadMessages(id));
      else this.messages.set([]);
    });
    // The speaker drives the "speaking" state; when it falls silent the turn passes back.
    effect(() => {
      const speaking = this.speaker.speaking();
      untracked(() => {
        if (speaking && this.voiceState() === 'thinking') this.voiceState.set('speaking');
        if (!speaking) this.replayId.set(null);
      });
    });
    // A live call drives the voice panel state.
    effect(() => {
      const call = this.liveCall();
      if (!call) return;
      const st = call.state();
      const muted = call.muted();
      untracked(() => {
        if (st === 'connecting') this.voiceState.set('thinking');
        else if (st === 'speaking') this.voiceState.set('speaking');
        else if (st === 'listening') this.voiceState.set(muted ? 'paused' : 'listening');
      });
    });
    inject(DestroyRef).onDestroy(() => {
      studyTimer.inCall.set(false);
      this.endVoice();
      this.streamSub?.unsubscribe();
    });
  }

  // ------------------------------------------------------------- conversations

  protected open(id: string): void {
    void this.router.navigate([], { queryParams: { c: id } });
  }

  protected backToList(): void {
    this.endVoice();
    void this.router.navigate([], { queryParams: {} });
  }

  protected newConversation(): void {
    this.api.create().subscribe({
      next: (conv) => {
        this.conversations.update((list) => [conv, ...list]);
        this.open(conv.id);
      },
      error: () => this.toast.error(this.i18n.t('error.genericBody')),
    });
  }

  /** Voice mode needs a conversation: reuse the open one or start a new one. */
  private async ensureConversation(): Promise<string | null> {
    const existing = this.c();
    if (existing) return existing;
    try {
      const conv = await firstValueFrom(this.api.create());
      this.conversations.update((list) => [conv, ...list]);
      await this.router.navigate([], { queryParams: { c: conv.id } });
      return conv.id;
    } catch {
      this.toast.error(this.i18n.t('error.genericBody'));
      return null;
    }
  }

  protected deleteCurrent(): void {
    const id = this.c();
    if (!id) return;
    this.api.delete(id).subscribe({
      next: () => {
        this.conversations.update((list) => list.filter((x) => x.id !== id));
        this.backToList();
      },
      error: () => this.toast.error(this.i18n.t('error.genericBody')),
    });
  }

  // ------------------------------------------------------------- text chat

  protected onKeydown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && !event.shiftKey && !event.isComposing) {
      event.preventDefault();
      this.send();
    }
  }

  protected send(): void {
    const text = this.draft().trim();
    if (!this.c() || !this.canSend()) return;
    this.draft.set('');
    this.ask(this.c()!, text, false);
  }

  /** Language of a message's unmarked text (voice replies are always in Arabic script). */
  protected langOf(m: TutorMessage | string, role: 'TUTOR' | 'STUDENT' = 'TUTOR'): SegmentLang {
    // Direction follows the text itself: a French or English reply stays LTR even when the student
    // reads Derja in Arabic letters. Before any letter has arrived (start of a stream), fall back to
    // the student's script so the bubble does not flip.
    const text = (typeof m === 'string' ? m : m.content).replace(/⟦[^⟧]*⟧/g, '');
    if (ARABIC.test(text)) return 'ar';
    if (role === 'TUTOR' && this.script() !== 'LATIN' && !/\p{L}/u.test(text)) return 'ar';
    return 'fr';
  }

  /**
   * Sends one student turn and streams the reply into the thread. In voice mode every complete
   * sentence is spoken as soon as it arrives.
   */
  private ask(id: string, text: string, voice: boolean): void {
    this.sending.set(true);
    this.pending.set(text);
    this.streamText.set('');
    this.silenced = false;
    this.scrollDown();
    const chunker = voice ? new SentenceChunker() : null;
    const speak = (chunks: string[]) => {
      if (!this.silenced && this.voiceOpen()) chunks.forEach((s) => this.speaker.enqueue(s));
    };
    let finished = false;
    this.streamSub?.unsubscribe();
    this.streamSub = this.api.stream(id, text, voice, voice ? this.voiceLang() : null).subscribe({
      next: (ev) => {
        if (ev.type === 'delta') {
          this.streamText.update((t) => (t ?? '') + ev.text);
          if (chunker) speak(chunker.push(ev.text));
          this.scrollDown(true);
        } else if (ev.type === 'done') {
          finished = true;
          if (chunker) speak(chunker.flush());
          this.onExchange(id, text, ev.exchange);
          if (voice) void this.afterVoiceReply();
        } else {
          finished = true;
          this.onSendError(text, { status: 503, code: ev.code }, voice);
        }
      },
      error: (e: unknown) => {
        finished = true;
        this.onSendError(text, e, voice);
      },
      complete: () => {
        if (!finished) this.onSendError(text, { status: 0, code: 'NETWORK' }, voice);
      },
    });
  }

  private onExchange(id: string, text: string, ex: TutorExchange): void {
    this.sending.set(false);
    this.pending.set(null);
    this.streamText.set(null);
    this.messages.update((m) => [...m, ex.student, ex.tutor]);
    this.status.update((s) =>
      s
        ? {
            ...s,
            remainingToday: ex.remainingToday,
            messagesUsedToday: s.dailyMessageLimit - ex.remainingToday,
          }
        : s,
    );
    this.conversations.update((list) => {
      const conv = list.find((x) => x.id === id);
      const title =
        conv && conv.title === 'Nouvelle conversation' ? text.slice(0, 60) : conv?.title;
      return conv
        ? [
            { ...conv, title: title ?? conv.title, updatedAt: ex.tutor.createdAt },
            ...list.filter((x) => x.id !== id),
          ]
        : list;
    });
    if (ex.truncated) this.toast.show(this.i18n.t('tutor.truncated'));
    this.scrollDown();
  }

  private onSendError(text: string, e: unknown, voice: boolean): void {
    this.sending.set(false);
    this.pending.set(null);
    this.streamText.set(null);
    if (!voice) this.draft.set(text); // never lose what the student wrote
    const err = toApiError(e);
    if (err.code === 'TUTOR_UNAVAILABLE') {
      this.status.update((s) => (s ? { ...s, available: false } : s));
      this.endVoice();
    } else if (err.code === 'TUTOR_QUOTA_EXCEEDED') {
      this.status.update((s) => (s ? { ...s, remainingToday: 0 } : s));
      this.toast.error(this.i18n.t('tutor.quota'));
      this.endVoice();
    } else if (err.code === 'TUTOR_DAY_FULL') {
      this.toast.error(this.i18n.t('ai.error.dayFull'));
      this.endVoice();
    } else if (err.code === 'TUTOR_BUDGET_EXHAUSTED') {
      this.toast.error(this.i18n.t('tutor.budget'));
      this.endVoice();
    } else {
      this.toast.error(
        err.status === 0 ? this.i18n.t('error.offlineBody') : this.i18n.t('tutor.failed'),
      );
      if (voice && this.voiceOpen()) this.voiceState.set('paused');
    }
  }

  // ------------------------------------------------------------- voice mode

  protected async startVoice(): Promise<void> {
    this.voiceError.set(null);
    if (this.liveAvailable()) return this.startLive();
    this.speaker.unlock();
    if (!this.available() || this.remaining() <= 0) return;
    if (!this.recognitionSupported) {
      this.voiceState.set('paused');
      this.voiceError.set('tutor.voice.unsupported');
      return;
    }
    this.voiceState.set('paused');
    const micOk = await this.mic.open();
    if (!micOk) {
      this.voiceError.set('tutor.voice.denied');
      return;
    }
    const id = await this.ensureConversation();
    if (!id || this.voiceState() === 'idle') return;
    this.silentTurns = 0;
    this.listen();
  }

  /** Real-time call: the teacher hears the student's voice directly and answers out loud. */
  private async startLive(): Promise<void> {
    this.voiceState.set('thinking');
    const id = await this.ensureConversation();
    if (!id || this.voiceState() === 'idle') return;
    let call: LiveCall;
    try {
      const session = await firstValueFrom(
        this.api.startLive({ conversationId: id, voiceLang: this.voiceLang() }),
      );
      this.liveSessionId = session.sessionId;
      this.liveConversationId = session.conversationId;
      call = new LiveCall(session, { onClosed: (r) => this.finishLive(r) });
      this.liveCall.set(call);
    } catch (e) {
      const err = toApiError(e);
      if (err.code === 'LIVE_QUOTA_EXCEEDED') {
        this.status.update((s) =>
          s?.live ? { ...s, live: { ...s.live, secondsLeftToday: 0 } } : s,
        );
        this.toast.error(this.i18n.t('tutor.live.quota'));
        this.voiceState.set('idle');
      } else if (err.code === 'SUBSCRIPTION_REQUIRED') {
        this.voiceState.set('idle');
        this.toast.error(this.i18n.t('tutor.failed'));
      } else {
        this.fallBackToClassicVoice();
      }
      return;
    }
    try {
      await call.start();
    } catch (e) {
      const micDenied = e instanceof Error && e.message === 'mic';
      this.finishLive(micDenied ? 'mic' : 'dropped', true);
      if (micDenied) {
        this.voiceState.set('paused');
        this.voiceError.set('tutor.voice.denied');
      } else {
        this.fallBackToClassicVoice();
      }
    }
  }

  private fallBackToClassicVoice(): void {
    this.liveBroken.set(true);
    this.toast.error(this.i18n.t('tutor.live.failed'));
    this.voiceState.set('idle');
    void this.startVoice();
  }

  /** Hangs up (or reacts to the call ending) and saves the transcript into the conversation. */
  private finishLive(reason: LiveEndReason, silent = false): void {
    const call = this.liveCall();
    if (!call) return;
    this.liveCall.set(null);
    const { turns, seconds } = call.end();
    const sessionId = this.liveSessionId;
    const conversationId = this.liveConversationId;
    this.liveSessionId = this.liveConversationId = null;
    if (!silent && reason !== 'user') this.voiceState.set('idle');
    if (!silent && reason === 'time') this.toast.success(this.i18n.t('tutor.live.timeUp'));
    if (!silent && reason === 'dropped') this.toast.error(this.i18n.t('tutor.live.dropped'));
    if (!sessionId) return;
    this.api.endLive(sessionId, { seconds, turns }).subscribe({
      next: (r) => {
        this.status.update((s) =>
          s?.live ? { ...s, live: { ...s.live, secondsLeftToday: r.secondsLeftToday } } : s,
        );
        if (r.savedTurns > 0 && conversationId && this.c() === conversationId) {
          this.loadMessages(conversationId);
        }
      },
      error: () => undefined,
    });
  }

  protected endVoice(): void {
    if (this.liveCall()) {
      this.finishLive('user');
      this.voiceError.set(null);
      this.voiceState.set('idle');
      return;
    }
    this.recognizer.abort();
    this.speaker.stop();
    this.mic.close();
    this.silenced = true;
    this.transcript.set('');
    this.voiceError.set(null);
    this.voiceState.set('idle');
  }

  /** The orb is the main control: tap to send what you said, interrupt, or resume. */
  protected tapOrb(): void {
    const call = this.liveCall();
    if (call) {
      if (this.voiceState() === 'speaking') call.interrupt();
      else if (this.voiceState() === 'paused') call.setMuted(false);
      else if (this.voiceState() === 'listening') call.setMuted(true);
      return;
    }
    switch (this.voiceState()) {
      case 'listening':
        this.recognizer.stop();
        break;
      case 'speaking':
        this.interrupt();
        break;
      case 'paused':
        this.voiceError.set(null);
        this.silentTurns = 0;
        if (this.recognitionSupported) this.listen();
        break;
      default:
        break;
    }
  }

  protected interrupt(): void {
    const call = this.liveCall();
    if (call) return call.interrupt();
    this.silenced = true;
    this.speaker.stop();
    if (this.voiceOpen()) this.listen();
  }

  protected pauseVoice(): void {
    const call = this.liveCall();
    if (call) return call.setMuted(true);
    this.recognizer.abort();
    this.speaker.stop();
    this.silenced = true;
    this.transcript.set('');
    this.voiceState.set('paused');
  }

  protected setVoiceLang(lang: VoiceLang): void {
    this.voiceLang.set(lang);
    safeStorage.set(VOICE_LANG_KEY, lang);
    const call = this.liveCall();
    if (call) {
      const name =
        lang === 'ar-TN' ? 'Tunisian Derja' : lang === 'fr-FR' ? 'French' : 'German practice';
      call.note(`(The student now prefers ${name} for explanations. Switch from your next sentence.)`);
      return;
    }
    if (this.voiceState() === 'listening') this.listen();
  }

  private listen(): void {
    const id = this.c();
    if (!id || this.remaining() <= 0) {
      this.voiceState.set('paused');
      return;
    }
    this.transcript.set('');
    this.voiceState.set('listening');
    this.recognizer.start(this.voiceLang(), {
      onTranscript: (t) => this.transcript.set(t),
      onUtterance: (t) => {
        if (this.voiceState() !== 'listening') return;
        if (t) {
          this.silentTurns = 0;
          this.voiceState.set('thinking');
          this.ask(id, t, true);
        } else if (++this.silentTurns < 3) {
          this.listen(); // brief silence: keep the floor open
        } else {
          this.voiceState.set('paused');
        }
      },
      onError: (code) => {
        if (this.voiceState() !== 'listening') return;
        if (code === 'no-speech' && ++this.silentTurns < 3) return this.listen();
        this.voiceState.set('paused');
        this.voiceError.set(
          code === 'not-allowed'
            ? 'tutor.voice.denied'
            : code === 'network'
              ? 'tutor.voice.network'
              : 'tutor.voice.noSpeech',
        );
      },
    });
  }

  /** After the reply has been spoken, hand the turn back to the student. */
  private async afterVoiceReply(): Promise<void> {
    await this.speaker.whenIdle();
    const s = this.voiceState();
    if (s === 'speaking' || s === 'thinking') this.listen();
  }

  // ------------------------------------------------------------- audio helpers

  /** Replay one teacher message aloud (works without voice mode, also in Firefox). */
  protected toggleReplay(m: TutorMessage): void {
    if (this.replayId() === m.id) {
      this.speaker.stop();
      return;
    }
    this.speaker.unlock();
    this.speaker.speakText(m.content);
    this.replayId.set(m.id);
  }

  /** Dictate into the composer instead of typing. */
  protected toggleDictation(): void {
    if (this.dictating()) {
      this.recognizer.stop();
      return;
    }
    const base = this.draft().trim();
    this.dictating.set(true);
    this.recognizer.start(this.voiceLang(), {
      onTranscript: (t) => this.draft.set((base ? base + ' ' : '') + t),
      onUtterance: () => this.dictating.set(false),
      onError: (code) => {
        this.dictating.set(false);
        if (code === 'not-allowed') this.toast.error(this.i18n.t('tutor.voice.denied'));
      },
    });
  }

  private loadMessages(id: string): void {
    this.loadingMessages.set(true);
    this.api.messages(id).subscribe({
      next: (m) => {
        this.messages.set(m);
        this.loadingMessages.set(false);
        this.scrollDown();
      },
      error: (e: unknown) => {
        this.loadingMessages.set(false);
        if (toApiError(e).status === 404) this.backToList();
        else this.toast.error(this.i18n.t('error.genericBody'));
      },
    });
  }

  private scrollDown(onlyIfNearBottom = false): void {
    setTimeout(() => {
      const el = this.thread()?.nativeElement;
      if (!el) return;
      if (onlyIfNearBottom && el.scrollHeight - el.scrollTop - el.clientHeight > 160) return;
      el.scrollTop = el.scrollHeight;
    });
  }
}
