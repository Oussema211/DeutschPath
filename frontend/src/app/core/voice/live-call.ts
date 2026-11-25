import { signal } from '@angular/core';

/** What the backend returns when a call starts (single-use token for Gemini Live). */
export interface LiveSession {
  sessionId: string;
  conversationId: string;
  token: string;
  websocketUrl: string;
  model: string;
  maxSeconds: number;
  secondsLeftToday: number;
  expiresAt: string;
}

export interface LiveTurn {
  role: 'STUDENT' | 'TUTOR';
  text: string;
}

export type LiveState = 'connecting' | 'listening' | 'speaking' | 'closed';
export type LiveEndReason = 'user' | 'time' | 'dropped' | 'mic';

export interface LiveHandlers {
  /** The call stopped on its own (time limit, network, server) — not after end(). */
  onClosed(reason: LiveEndReason): void;
}

const OUTPUT_RATE = 24000;

/**
 * One real-time voice call with the AI teacher over the Gemini Live WebSocket.
 * The microphone streams 16 kHz PCM; the teacher's 24 kHz audio is scheduled gap-free and cut
 * instantly when the student talks over it (barge-in). Both sides are transcribed so the call can
 * be saved into the conversation afterwards.
 */
export class LiveCall {
  readonly state = signal<LiveState>('connecting');
  /** 0..1 loudness: the student's mic while listening, the teacher's voice while speaking. */
  readonly level = signal(0);
  /** Live captions of the current turn. */
  readonly studentCaption = signal('');
  readonly tutorCaption = signal('');
  readonly secondsLeft = signal(0);
  readonly muted = signal(false);

  private ws: WebSocket | null = null;
  private micStream: MediaStream | null = null;
  private micCtx: AudioContext | null = null;
  private micNode: AudioWorkletNode | null = null;
  private outCtx: AudioContext | null = null;
  private analyser: AnalyserNode | null = null;
  private sources = new Set<AudioBufferSourceNode>();
  private nextTime = 0;
  private dropUntilTurnEnd = false;
  private turns: LiveTurn[] = [];
  private startedAt = 0;
  private timer: ReturnType<typeof setInterval> | null = null;
  private raf = 0;
  private finished = false;

  constructor(
    private readonly session: LiveSession,
    private readonly handlers: LiveHandlers,
  ) {
    this.secondsLeft.set(session.maxSeconds);
  }

  /** Must be called from a user gesture (microphone permission, audio autoplay). */
  async start(): Promise<void> {
    this.outCtx = new AudioContext({ sampleRate: OUTPUT_RATE });
    void this.outCtx.resume();
    this.analyser = this.outCtx.createAnalyser();
    this.analyser.fftSize = 256;
    this.analyser.connect(this.outCtx.destination);

    try {
      this.micStream = await navigator.mediaDevices.getUserMedia({
        audio: { channelCount: 1, echoCancellation: true, noiseSuppression: true, autoGainControl: true },
      });
    } catch {
      this.stop();
      throw new Error('mic');
    }
    this.micCtx = new AudioContext();
    await this.micCtx.audioWorklet.addModule('/live-mic-worklet.js');
    const src = this.micCtx.createMediaStreamSource(this.micStream);
    this.micNode = new AudioWorkletNode(this.micCtx, 'live-mic');
    this.micNode.port.onmessage = (e: MessageEvent<{ pcm: ArrayBuffer; level: number }>) =>
      this.onMicChunk(e.data.pcm, e.data.level);
    src.connect(this.micNode);

    const url = `${this.session.websocketUrl}?access_token=${encodeURIComponent(this.session.token)}`;
    this.ws = new WebSocket(url);
    this.ws.onopen = () =>
      this.ws?.send(JSON.stringify({ setup: { model: `models/${this.session.model}` } }));
    this.ws.onmessage = (ev) => void this.onMessage(ev.data);
    this.ws.onclose = () => this.closedByRemote('dropped');
    this.ws.onerror = () => this.closedByRemote('dropped');
  }

  /** Silence the microphone without hanging up. */
  setMuted(muted: boolean): void {
    this.muted.set(muted);
    if (muted) this.send({ realtimeInput: { audioStreamEnd: true } });
  }

  /** Stop the teacher talking right now (also happens automatically when the student speaks). */
  interrupt(): void {
    this.flushPlayback();
    this.dropUntilTurnEnd = true;
    this.closeTurn(true);
  }

  /** A short text note to the teacher during the call (e.g. a language preference change). */
  note(text: string): void {
    this.send({ realtimeInput: { text } });
  }

  /** Hang up: returns the transcript and the seconds used, for the backend to save. */
  end(): { turns: LiveTurn[]; seconds: number } {
    this.closeTurn(false);
    const seconds = this.startedAt ? Math.round((Date.now() - this.startedAt) / 1000) : 0;
    this.stop();
    return { turns: this.turns.slice(), seconds };
  }

  // ---------------------------------------------------------------- internals

  private onMicChunk(pcm: ArrayBuffer, level: number): void {
    if (this.state() === 'listening' || this.state() === 'connecting') {
      this.level.set(this.muted() ? 0 : Math.min(1, level * 4));
    }
    if (this.muted() || !this.startedAt) return;
    this.send({ realtimeInput: { audio: { data: toBase64(pcm), mimeType: 'audio/pcm;rate=16000' } } });
  }

  private async onMessage(data: unknown): Promise<void> {
    const text = typeof data === 'string' ? data : await (data as Blob).text();
    let m: LiveServerMessage;
    try {
      m = JSON.parse(text) as LiveServerMessage;
    } catch {
      return;
    }
    if (m.setupComplete) {
      this.startedAt = Date.now();
      this.state.set('listening');
      this.timer = setInterval(() => this.tick(), 1000);
      // Live models wait for input: let the teacher open the call.
      this.note('(The student just joined the voice call. Greet them briefly and start.)');
      return;
    }
    if (m.goAway) return; // the session will close; onclose ends the call
    const sc = m.serverContent;
    if (!sc) return;
    if (sc.inputTranscription?.text) this.studentCaption.update((t) => t + sc.inputTranscription!.text);
    if (sc.interrupted) {
      // The student talked over the teacher: stop the voice at once.
      this.flushPlayback();
      this.closeTurn(true);
      this.dropUntilTurnEnd = false;
      return;
    }
    if (!this.dropUntilTurnEnd) {
      if (sc.outputTranscription?.text) this.tutorCaption.update((t) => t + sc.outputTranscription!.text);
      for (const p of sc.modelTurn?.parts ?? []) {
        if (p.inlineData?.data) this.play(p.inlineData.data);
      }
    }
    if (sc.turnComplete) {
      this.dropUntilTurnEnd = false;
      this.closeTurn(false);
    }
  }

  /** Records the finished exchange (student words first, then the teacher's answer). */
  private closeTurn(cut: boolean): void {
    const student = this.studentCaption().trim();
    const tutor = this.tutorCaption().trim();
    if (student) this.turns.push({ role: 'STUDENT', text: student });
    if (tutor) this.turns.push({ role: 'TUTOR', text: cut ? `${tutor} …` : tutor });
    this.studentCaption.set('');
    this.tutorCaption.set('');
  }

  private play(b64: string): void {
    const ctx = this.outCtx;
    if (!ctx || !this.analyser) return;
    const bytes = fromBase64(b64);
    const samples = new Int16Array(bytes.buffer, bytes.byteOffset, Math.floor(bytes.byteLength / 2));
    if (!samples.length) return;
    const buf = ctx.createBuffer(1, samples.length, OUTPUT_RATE);
    const ch = buf.getChannelData(0);
    for (let i = 0; i < samples.length; i++) ch[i] = samples[i] / 0x8000;
    const src = ctx.createBufferSource();
    src.buffer = buf;
    src.connect(this.analyser);
    this.nextTime = Math.max(this.nextTime, ctx.currentTime + 0.02);
    src.start(this.nextTime);
    this.nextTime += buf.duration;
    this.sources.add(src);
    src.onended = () => {
      this.sources.delete(src);
      if (!this.sources.size && this.state() === 'speaking') {
        this.state.set('listening');
        cancelAnimationFrame(this.raf);
        this.level.set(0);
      }
    };
    if (this.state() !== 'speaking') {
      this.state.set('speaking');
      this.meter();
    }
  }

  private flushPlayback(): void {
    for (const s of this.sources) {
      s.onended = null;
      try {
        s.stop();
      } catch {
        /* already stopped */
      }
    }
    this.sources.clear();
    this.nextTime = 0;
    cancelAnimationFrame(this.raf);
    this.level.set(0);
    if (this.state() === 'speaking') this.state.set('listening');
  }

  private meter(): void {
    const a = this.analyser;
    if (!a) return;
    const data = new Uint8Array(a.frequencyBinCount);
    const tick = () => {
      a.getByteTimeDomainData(data);
      let sum = 0;
      for (const v of data) sum += (v - 128) * (v - 128);
      this.level.set(Math.min(1, (Math.sqrt(sum / data.length) / 128) * 3.2));
      this.raf = requestAnimationFrame(tick);
    };
    cancelAnimationFrame(this.raf);
    this.raf = requestAnimationFrame(tick);
  }

  private tick(): void {
    const left = this.session.maxSeconds - Math.round((Date.now() - this.startedAt) / 1000);
    this.secondsLeft.set(Math.max(0, left));
    if (left <= 0) this.closedByRemote('time');
  }

  private send(msg: object): void {
    if (this.ws?.readyState === WebSocket.OPEN) this.ws.send(JSON.stringify(msg));
  }

  private closedByRemote(reason: LiveEndReason): void {
    if (this.finished) return;
    this.handlers.onClosed(reason);
  }

  private stop(): void {
    this.finished = true;
    this.state.set('closed');
    if (this.timer) clearInterval(this.timer);
    cancelAnimationFrame(this.raf);
    this.level.set(0);
    if (this.ws) {
      this.ws.onclose = null;
      this.ws.onerror = null;
      this.ws.onmessage = null;
      if (this.ws.readyState <= WebSocket.OPEN) this.ws.close(1000);
      this.ws = null;
    }
    this.flushPlayback();
    this.micNode?.port.close();
    this.micNode?.disconnect();
    this.micStream?.getTracks().forEach((t) => t.stop());
    void this.micCtx?.close().catch(() => undefined);
    void this.outCtx?.close().catch(() => undefined);
    this.micCtx = this.outCtx = null;
    this.micStream = null;
  }
}

interface LiveServerMessage {
  setupComplete?: object;
  goAway?: { timeLeft?: string };
  serverContent?: {
    modelTurn?: { parts?: { inlineData?: { data?: string; mimeType?: string } }[] };
    turnComplete?: boolean;
    interrupted?: boolean;
    inputTranscription?: { text?: string };
    outputTranscription?: { text?: string };
  };
}

function toBase64(buf: ArrayBuffer): string {
  const bytes = new Uint8Array(buf);
  let s = '';
  for (let i = 0; i < bytes.length; i += 0x8000) {
    s += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
  }
  return btoa(s);
}

function fromBase64(b64: string): Uint8Array {
  const s = atob(b64);
  const out = new Uint8Array(s.length);
  for (let i = 0; i < s.length; i++) out[i] = s.charCodeAt(i);
  return out;
}
