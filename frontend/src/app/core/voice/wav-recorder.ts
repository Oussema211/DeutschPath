import { Injectable, NgZone, inject, signal } from '@angular/core';

/** Target format sent to the server: 16 kHz, mono, 16-bit PCM WAV (~32 KB per second). */
export const WAV_SAMPLE_RATE = 16000;

/**
 * Records the microphone with MediaRecorder (whatever codec the browser supports), then decodes
 * and resamples to a 16 kHz mono PCM WAV. A uniform, uncompressed format lets the server verify
 * the real duration and keeps speech recognition quality high. Audio never leaves the device until
 * the student presses "send".
 */
@Injectable({ providedIn: 'root' })
export class WavRecorder {
  private readonly zone = inject(NgZone);

  readonly recording = signal(false);
  readonly seconds = signal(0);
  /** 0..1 input loudness for a live meter. */
  readonly level = signal(0);

  private recorder: MediaRecorder | null = null;
  private stream: MediaStream | null = null;
  private chunks: Blob[] = [];
  private timer: ReturnType<typeof setInterval> | undefined;
  private meterCtx: AudioContext | null = null;
  private raf = 0;
  private startedAt = 0;
  private stopResolve: ((blob: Blob) => void) | null = null;

  static supported(): boolean {
    return typeof navigator !== 'undefined' && !!navigator.mediaDevices?.getUserMedia && typeof MediaRecorder !== 'undefined';
  }

  /**
   * Starts recording. After `maxSeconds` it calls `onMax`, which must call `stop()` to get the
   * recording. Rejects if the microphone is denied.
   */
  async start(maxSeconds: number, onMax: () => void): Promise<void> {
    if (this.recording()) return;
    this.stream = await navigator.mediaDevices.getUserMedia({
      audio: { channelCount: 1, echoCancellation: true, noiseSuppression: true },
    });
    this.chunks = [];
    this.recorder = new MediaRecorder(this.stream);
    this.recorder.ondataavailable = (e) => {
      if (e.data.size) this.chunks.push(e.data);
    };
    this.recorder.onstop = () => {
      const blob = new Blob(this.chunks, { type: this.recorder?.mimeType || 'audio/webm' });
      this.stopResolve?.(blob);
      this.stopResolve = null;
    };
    this.recorder.start(250);
    this.startedAt = performance.now();
    this.recording.set(true);
    this.seconds.set(0);
    this.startMeter(this.stream);
    this.timer = setInterval(() => {
      const s = (performance.now() - this.startedAt) / 1000;
      this.zone.run(() => this.seconds.set(Math.floor(s)));
      if (s >= maxSeconds) {
        clearInterval(this.timer);
        this.zone.run(onMax);
      }
    }, 200);
  }

  /** Stops and returns the raw recording (browser codec). */
  stop(): Promise<Blob> {
    return new Promise<Blob>((resolve) => {
      if (!this.recorder || this.recorder.state === 'inactive') {
        resolve(new Blob(this.chunks));
        return;
      }
      this.stopResolve = resolve;
      this.recorder.stop();
      this.cleanup();
    });
  }

  cancel(): void {
    this.stopResolve = null;
    if (this.recorder && this.recorder.state !== 'inactive') this.recorder.stop();
    this.cleanup();
    this.chunks = [];
  }

  private cleanup(): void {
    clearInterval(this.timer);
    cancelAnimationFrame(this.raf);
    this.stream?.getTracks().forEach((t) => t.stop());
    this.stream = null;
    void this.meterCtx?.close().catch(() => undefined);
    this.meterCtx = null;
    this.recording.set(false);
    this.level.set(0);
  }

  private startMeter(stream: MediaStream): void {
    try {
      this.meterCtx = new AudioContext();
      const analyser = this.meterCtx.createAnalyser();
      analyser.fftSize = 512;
      this.meterCtx.createMediaStreamSource(stream).connect(analyser);
      const data = new Uint8Array(analyser.fftSize);
      const tick = () => {
        analyser.getByteTimeDomainData(data);
        let peak = 0;
        for (const v of data) peak = Math.max(peak, Math.abs(v - 128));
        this.level.set(Math.min(1, peak / 64));
        this.raf = requestAnimationFrame(tick);
      };
      this.zone.runOutsideAngular(() => (this.raf = requestAnimationFrame(tick)));
    } catch {
      /* no meter: recording still works */
    }
  }
}

/** Decodes any browser recording and converts it to 16 kHz mono 16-bit PCM WAV. */
export async function toWav16k(recording: Blob): Promise<{ wav: Blob; seconds: number }> {
  const ctx = new AudioContext();
  try {
    const decoded = await ctx.decodeAudioData(await recording.arrayBuffer());
    const length = Math.max(1, Math.ceil(decoded.duration * WAV_SAMPLE_RATE));
    const offline = new OfflineAudioContext(1, length, WAV_SAMPLE_RATE);
    const src = offline.createBufferSource();
    src.buffer = decoded;
    src.connect(offline.destination);
    src.start();
    const rendered = await offline.startRendering();
    return { wav: encodeWav(rendered.getChannelData(0), WAV_SAMPLE_RATE), seconds: decoded.duration };
  } finally {
    void ctx.close().catch(() => undefined);
  }
}

/** PCM16 little-endian WAV from float samples in [-1, 1]. */
export function encodeWav(samples: Float32Array, sampleRate: number): Blob {
  const buffer = new ArrayBuffer(44 + samples.length * 2);
  const v = new DataView(buffer);
  const ascii = (offset: number, s: string) => {
    for (let i = 0; i < s.length; i++) v.setUint8(offset + i, s.charCodeAt(i));
  };
  ascii(0, 'RIFF');
  v.setUint32(4, 36 + samples.length * 2, true);
  ascii(8, 'WAVE');
  ascii(12, 'fmt ');
  v.setUint32(16, 16, true);
  v.setUint16(20, 1, true); // PCM
  v.setUint16(22, 1, true); // mono
  v.setUint32(24, sampleRate, true);
  v.setUint32(28, sampleRate * 2, true);
  v.setUint16(32, 2, true);
  v.setUint16(34, 16, true);
  ascii(36, 'data');
  v.setUint32(40, samples.length * 2, true);
  let o = 44;
  for (const s of samples) {
    const c = Math.max(-1, Math.min(1, s));
    v.setInt16(o, c < 0 ? c * 0x8000 : c * 0x7fff, true);
    o += 2;
  }
  return new Blob([buffer], { type: 'audio/wav' });
}
