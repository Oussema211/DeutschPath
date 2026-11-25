/**
 * Cuts a streamed reply into speakable chunks as soon as a sentence is complete, so speech can start
 * while the model is still writing. Never cuts inside a ⟦German⟧ span (it must be spoken whole, in
 * German). Very short sentences are merged with the next one to avoid choppy prosody.
 */
export class SentenceChunker {
  private buffer = '';

  constructor(
    private readonly minChars = 28,
    private readonly maxChars = 240,
  ) {}

  /** Adds streamed text; returns the chunks that are now complete. */
  push(delta: string): string[] {
    this.buffer += delta;
    const out: string[] = [];
    for (;;) {
      const cut = this.findCut();
      if (cut < 0) break;
      const chunk = this.buffer.slice(0, cut).trim();
      this.buffer = this.buffer.slice(cut);
      if (chunk) out.push(chunk);
    }
    return out;
  }

  /** Returns whatever is left (end of the stream). */
  flush(): string[] {
    const rest = this.buffer.trim();
    this.buffer = '';
    return rest ? [rest] : [];
  }

  private findCut(): number {
    const b = this.buffer;
    let depth = 0;
    let lastSoft = -1;
    for (let i = 0; i < b.length; i++) {
      const ch = b[i];
      if (ch === '⟦') depth++;
      else if (ch === '⟧') depth = Math.max(0, depth - 1);
      if (depth > 0) continue;
      if (ch === '\n' && i + 1 >= this.minChars) return i + 1;
      if ('.!?؟…'.includes(ch)) {
        // A boundary needs what follows: whitespace (or a closing quote then whitespace).
        const next = b[i + 1];
        if (next === undefined) return -1;
        if (/\s/.test(next) && i + 1 >= this.minChars) return i + 1;
      }
      if ((ch === ',' || ch === '،' || ch === ':' || ch === ';') && /\s/.test(b[i + 1] ?? '')) lastSoft = i + 1;
    }
    if (b.length > this.maxChars && depth === 0) {
      if (lastSoft > this.minChars) return lastSoft;
      const space = b.lastIndexOf(' ', this.maxChars);
      if (space > this.minChars) return space + 1;
    }
    return -1;
  }
}
