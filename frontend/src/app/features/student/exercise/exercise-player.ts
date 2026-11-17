import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  input,
  output,
  signal,
  untracked,
} from '@angular/core';
import type { AnswerPayload, Exercise, ExerciseOption } from '../../../core/api/models';
import { I18nService } from '../../../core/i18n/i18n.service';
import { Icon } from '../../../design-system/icon/icon';

interface PromptPart {
  text: string;
  blank: number | null;
}

/**
 * Renders one exercise of any type and emits the student's answer payload (or null while the
 * answer is incomplete). Grading always happens on the server.
 */
@Component({
  selector: 'dp-exercise-player',
  imports: [Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './exercise-player.html',
  styleUrl: './exercise-player.css',
})
export class ExercisePlayer {
  readonly exercise = input.required<Exercise>();
  readonly disabled = input<boolean>(false);
  /** Increment to clear the current answer (e.g. "try again") for the same exercise. */
  readonly attempt = input<number>(0);
  readonly answerChange = output<AnswerPayload | null>();

  protected readonly i18n = inject(I18nService);

  // Per-type state
  protected readonly selected = signal<string | null>(null);
  protected readonly blanks = signal<string[]>([]);
  protected readonly text = signal('');
  protected readonly order = signal<string[]>([]);
  protected readonly activeLeft = signal<string | null>(null);
  protected readonly pairs = signal<Record<string, string>>({});

  protected readonly lefts = computed(() =>
    this.exercise().options.filter((o) => o.side === 'LEFT'),
  );
  protected readonly rights = computed(() =>
    this.exercise().options.filter((o) => o.side === 'RIGHT'),
  );
  protected readonly bank = computed(() =>
    this.exercise().options.filter((o) => !this.order().includes(o.id)),
  );
  protected readonly chosen = computed(() =>
    this.order()
      .map((id) => this.exercise().options.find((o) => o.id === id)!)
      .filter(Boolean),
  );

  /** Splits the prompt on "___" so blanks render inline; falls back to inputs below the prompt. */
  protected readonly promptParts = computed<PromptPart[] | null>(() => {
    const e = this.exercise();
    if (e.type !== 'FILL_BLANK' || !e.blankCount) return null;
    const pieces = e.prompt.split(/_{2,}/);
    if (pieces.length - 1 !== e.blankCount) return null;
    const parts: PromptPart[] = [];
    pieces.forEach((text, i) => {
      parts.push({ text, blank: null });
      if (i < pieces.length - 1) parts.push({ text: '', blank: i });
    });
    return parts;
  });

  protected readonly blankIndexes = computed(() =>
    Array.from({ length: this.exercise().blankCount ?? 0 }, (_, i) => i),
  );

  constructor() {
    // Reset only when a different exercise is shown or a new attempt starts — NOT when the same
    // exercise arrives as a fresh object from a refetch (that would wipe the student's answer).
    const resetKey = computed(() => `${this.exercise().id}#${this.attempt()}`);
    effect(() => {
      resetKey();
      const e = untracked(() => this.exercise());
      this.selected.set(null);
      this.blanks.set(Array.from({ length: e.blankCount ?? 0 }, () => ''));
      this.text.set('');
      this.order.set([]);
      this.activeLeft.set(null);
      this.pairs.set({});
      this.answerChange.emit(null);
    });
  }

  protected choose(id: string): void {
    if (this.disabled()) return;
    this.selected.set(id);
    this.answerChange.emit({ optionIds: [id] });
  }

  protected setBlank(i: number, value: string): void {
    const next = [...this.blanks()];
    next[i] = value;
    this.blanks.set(next);
    this.answerChange.emit(next.every((b) => b.trim()) ? { blanks: next } : null);
  }

  protected setText(value: string): void {
    this.text.set(value);
    this.answerChange.emit(value.trim() ? { text: value } : null);
  }

  protected pick(o: ExerciseOption): void {
    if (this.disabled()) return;
    this.order.update((ids) => [...ids, o.id]);
    this.emitOrder();
  }

  protected unpick(o: ExerciseOption): void {
    if (this.disabled()) return;
    this.order.update((ids) => ids.filter((id) => id !== o.id));
    this.emitOrder();
  }

  protected resetOrder(): void {
    if (this.disabled()) return;
    this.order.set([]);
    this.emitOrder();
  }

  private emitOrder(): void {
    const complete = this.order().length === this.exercise().options.length;
    this.answerChange.emit(complete ? { order: this.order() } : null);
  }

  protected selectLeft(o: ExerciseOption): void {
    if (this.disabled()) return;
    if (this.pairs()[o.id]) {
      const { [o.id]: _removed, ...rest } = this.pairs();
      this.pairs.set(rest);
      this.activeLeft.set(o.id);
      this.emitPairs();
      return;
    }
    this.activeLeft.set(this.activeLeft() === o.id ? null : o.id);
  }

  protected selectRight(o: ExerciseOption): void {
    const left = this.activeLeft();
    if (this.disabled() || !left) return;
    const next: Record<string, string> = {};
    for (const [l, r] of Object.entries(this.pairs())) if (r !== o.id) next[l] = r;
    next[left] = o.id;
    this.pairs.set(next);
    this.activeLeft.set(this.lefts().find((l) => !next[l.id])?.id ?? null);
    this.emitPairs();
  }

  protected rightPairedTo(rightId: string): string | null {
    const entry = Object.entries(this.pairs()).find(([, r]) => r === rightId);
    return entry ? entry[0] : null;
  }

  protected pairIndex(leftId: string): number {
    return this.lefts().findIndex((l) => l.id === leftId) + 1;
  }

  private emitPairs(): void {
    const p = this.pairs();
    const complete = this.lefts().every((l) => p[l.id]);
    this.answerChange.emit(
      complete ? { pairs: Object.entries(p).map(([left, right]) => ({ left, right })) } : null,
    );
  }
}
