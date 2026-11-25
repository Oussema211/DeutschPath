import { Injectable, signal } from '@angular/core';

/**
 * Microphone loudness (0..1) for the listening animation. Opening the stream also triggers the
 * permission prompt early, so a denial is reported before recognition starts.
 */
@Injectable({ providedIn: 'root' })
export class MicLevel {
  readonly level = signal(0);
  private stream: MediaStream | null = null;
  private ctx: AudioContext | null = null;
  private raf = 0;

  /** @returns false when the microphone is unavailable or permission was denied. */
  async open(): Promise<boolean> {
    if (this.stream) return true;
    try {
      this.stream = await navigator.mediaDevices.getUserMedia({
        audio: { echoCancellation: true, noiseSuppression: true },
      });
    } catch {
      return false;
    }
    try {
      this.ctx = new AudioContext();
      const analyser = this.ctx.createAnalyser();
      analyser.fftSize = 512;
      this.ctx.createMediaStreamSource(this.stream).connect(analyser);
      const data = new Uint8Array(analyser.frequencyBinCount);
      const tick = () => {
        analyser.getByteTimeDomainData(data);
        let sum = 0;
        for (const v of data) sum += (v - 128) * (v - 128);
        const rms = Math.sqrt(sum / data.length) / 128;
        // Smooth so the orb breathes instead of flickering.
        this.level.update((prev) => prev * 0.7 + Math.min(1, rms * 4) * 0.3);
        this.raf = requestAnimationFrame(tick);
      };
      this.raf = requestAnimationFrame(tick);
    } catch {
      /* level stays 0; recognition still works */
    }
    return true;
  }

  close(): void {
    cancelAnimationFrame(this.raf);
    this.stream?.getTracks().forEach((t) => t.stop());
    this.stream = null;
    void this.ctx?.close();
    this.ctx = null;
    this.level.set(0);
  }
}
