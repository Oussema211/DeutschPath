import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AiApi } from '../../core/api/ai-api';
import type { ExplainLang, WritingScores, WritingSubmission, WritingSummary } from '../../core/api/ai-models';
import { I18nService } from '../../core/i18n/i18n.service';
import type { MessageKey } from '../../core/i18n/messages.fr';
import { Badge, LevelBadge } from '../../design-system/badge/badge';
import { Button } from '../../design-system/button/button';
import { Icon } from '../../design-system/icon/icon';
import { ProgressRing } from '../../design-system/progress/progress';
import { ToastService } from '../../design-system/toast/toast';
import { RelativeTimePipe } from '../../shared/formatting';
import { createLoader } from '../../shared/loader';
import { aiErrorMessage } from './ai-errors';
import { badgeLevel, defaultExplainLang } from './levels';

const CRITERIA: { key: keyof WritingScores; label: MessageKey }[] = [
  { key: 'grammar', label: 'writing.criteria.grammar' },
  { key: 'vocabulary', label: 'writing.criteria.vocabulary' },
  { key: 'spelling', label: 'writing.criteria.spelling' },
  { key: 'structure', label: 'writing.criteria.structure' },
  { key: 'taskCompletion', label: 'writing.criteria.taskCompletion' },
];

const LANGS: ExplainLang[] = ['fr', 'en', 'ar', 'de'];

@Component({
  selector: 'dp-writing',
  imports: [FormsModule, RouterLink, Badge, LevelBadge, Button, Icon, ProgressRing, RelativeTimePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['../student/student.css', './practice.css'],
  templateUrl: './writing.html',
})
export class WritingPage {
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(AiApi);
  private readonly toast = inject(ToastService);

  /** Optional ?task=… (e.g. from a generated writing prompt). */
  readonly task = input<string | undefined>(undefined);

  protected readonly status = createLoader(() => this.api.status());
  protected readonly history = createLoader(() => this.api.writingHistory());

  protected readonly taskText = signal('');
  protected readonly text = signal('');
  protected readonly lang = signal<ExplainLang>(defaultExplainLang(this.i18n.locale()));
  protected readonly sending = signal(false);
  protected readonly result = signal<WritingSubmission | null>(null);
  protected readonly langs = LANGS;
  protected readonly level = badgeLevel;

  protected readonly maxChars = computed(() => this.status.data()?.maxWritingChars ?? 2500);
  protected readonly available = computed(() => this.status.data()?.available ?? true);
  protected readonly remaining = computed(
    () => this.status.data()?.remaining.find((r) => r.feature === 'WRITING')?.remaining ?? null,
  );
  protected readonly canSend = computed(() => {
    const t = this.text().trim();
    return !this.sending() && this.available() && t.length > 0 && t.length <= this.maxChars();
  });
  protected readonly criteria = computed(() => {
    const r = this.result();
    if (!r) return [];
    // A null or absent score means the criterion was not assessed (e.g. no task given): hide it.
    return CRITERIA.filter((c) => r.feedback.scores[c.key] != null).map((c) => ({
      label: c.label,
      value: r.feedback.scores[c.key] as number,
    }));
  });

  constructor() {
    effect(() => {
      const t = this.task();
      if (t) this.taskText.set(t.slice(0, 600));
    });
  }

  protected submit(): void {
    if (!this.canSend()) return;
    this.sending.set(true);
    this.api
      .correctWriting({ text: this.text().trim(), task: this.taskText().trim() || null, explainIn: this.lang() })
      .subscribe({
        next: (r) => {
          this.sending.set(false);
          this.result.set(r);
          this.history.reload();
          this.status.reload();
          queueMicrotask(() => document.getElementById('wr-result')?.focus());
        },
        error: (e: unknown) => {
          this.sending.set(false);
          this.toast.error(aiErrorMessage(e, this.i18n));
        },
      });
  }

  protected open(item: WritingSummary): void {
    this.api.writingSubmission(item.id).subscribe({
      next: (r) => {
        this.result.set(r);
        this.text.set(r.text);
        this.taskText.set(r.task ?? '');
      },
      error: (e: unknown) => this.toast.error(aiErrorMessage(e, this.i18n)),
    });
  }

  protected remove(item: WritingSummary): void {
    this.api.deleteWriting(item.id).subscribe({
      next: () => {
        if (this.result()?.id === item.id) this.result.set(null);
        this.history.reload();
      },
      error: (e: unknown) => this.toast.error(aiErrorMessage(e, this.i18n)),
    });
  }

  protected reset(): void {
    this.result.set(null);
    this.text.set('');
  }

  protected categoryKey(c: string): MessageKey {
    return ('writing.category.' + c) as MessageKey;
  }

  protected langKey(l: ExplainLang): MessageKey {
    return ('ai.lang.' + l) as MessageKey;
  }
}
