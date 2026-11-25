import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AiApi } from '../../core/api/ai-api';
import type {
  ExplainLang,
  PracticeAnswer,
  PracticeItem,
  PracticeItemResult,
  PracticeResult,
  PracticeSet,
  PracticeSkill,
} from '../../core/api/ai-models';
import { I18nService } from '../../core/i18n/i18n.service';
import type { MessageKey } from '../../core/i18n/messages.fr';
import { Badge, LevelBadge } from '../../design-system/badge/badge';
import { Button } from '../../design-system/button/button';
import { Icon } from '../../design-system/icon/icon';
import { ProgressRing } from '../../design-system/progress/progress';
import { ToastService } from '../../design-system/toast/toast';
import { createLoader } from '../../shared/loader';
import { aiErrorMessage, topicLabel } from './ai-errors';
import { badgeLevel, defaultExplainLang } from './levels';

const SKILLS: PracticeSkill[] = ['GRAMMAR', 'VOCABULARY', 'READING', 'WRITING'];
const LANGS: ExplainLang[] = ['fr', 'en', 'ar', 'de'];

@Component({
  selector: 'dp-drill',
  imports: [FormsModule, RouterLink, Badge, LevelBadge, Button, Icon, ProgressRing],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['../student/student.css', './practice.css'],
  templateUrl: './drill.html',
})
export class DrillPage {
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(AiApi);
  private readonly toast = inject(ToastService);

  /** Optional ?skill=GRAMMAR to preselect. */
  readonly skill = input<string | undefined>(undefined);

  protected readonly topics = createLoader(() => this.api.practiceTopics());
  protected readonly skills = SKILLS;
  protected readonly langs = LANGS;
  protected readonly badge = badgeLevel;

  protected readonly chosenSkill = signal<PracticeSkill>('GRAMMAR');
  protected readonly chosenTopic = signal<string | null>(null);
  protected readonly lang = signal<ExplainLang>(defaultExplainLang(this.i18n.locale()));
  protected readonly loading = signal(false);
  protected readonly set = signal<PracticeSet | null>(null);
  protected readonly answers = signal<PracticeAnswer[]>([]);
  protected readonly result = signal<PracticeResult | null>(null);
  protected readonly submitting = signal(false);
  protected readonly reported = signal(false);

  protected readonly topicList = computed(() => this.topics.data()?.topics[this.chosenSkill()] ?? []);
  protected readonly gradable = computed(() => (this.set()?.items ?? []).filter((i) => i.type !== 'WRITING_PROMPT').length);
  protected readonly complete = computed(() => {
    const s = this.set();
    if (!s) return false;
    return s.items.every((it, i) => it.type === 'WRITING_PROMPT' || answered(it, this.answers()[i]));
  });

  constructor() {
    effect(() => {
      const s = this.skill();
      if (s && (SKILLS as string[]).includes(s)) this.chosenSkill.set(s as PracticeSkill);
    });
  }

  protected pickSkill(s: PracticeSkill): void {
    this.chosenSkill.set(s);
    this.chosenTopic.set(null);
  }

  protected start(): void {
    if (this.loading()) return;
    this.loading.set(true);
    this.result.set(null);
    this.reported.set(false);
    this.api.practiceSet({ skill: this.chosenSkill(), topic: this.chosenTopic(), explainIn: this.lang() }).subscribe({
      next: (s) => {
        this.loading.set(false);
        this.set.set(s);
        this.answers.set(s.items.map(() => ({})));
        queueMicrotask(() => document.getElementById('dr-set')?.focus());
      },
      error: (e: unknown) => {
        this.loading.set(false);
        this.toast.error(aiErrorMessage(e, this.i18n));
      },
    });
  }

  protected answer(index: number, a: PracticeAnswer): void {
    if (this.result()) return;
    this.answers.update((list) => list.map((x, i) => (i === index ? a : x)));
  }

  protected submit(): void {
    const s = this.set();
    if (!s || !this.complete() || this.submitting()) return;
    this.submitting.set(true);
    this.api.submitPractice(s.id, this.answers()).subscribe({
      next: (r) => {
        this.submitting.set(false);
        this.result.set(r);
        queueMicrotask(() => document.getElementById('dr-score')?.focus());
      },
      error: (e: unknown) => {
        this.submitting.set(false);
        this.toast.error(aiErrorMessage(e, this.i18n));
      },
    });
  }

  protected report(): void {
    const s = this.set();
    if (!s || this.reported()) return;
    this.api.reportPractice(s.id).subscribe({
      next: () => {
        this.reported.set(true);
        this.toast.success(this.i18n.t('drill.reported'));
      },
      error: (e: unknown) => this.toast.error(aiErrorMessage(e, this.i18n)),
    });
  }

  protected itemResult(index: number): PracticeItemResult | null {
    return this.result()?.items.find((r) => r.index === index) ?? null;
  }

  protected topicName(t: string): string {
    return topicLabel(t, this.i18n);
  }

  protected skillKey(s: string): MessageKey {
    return ('skill.' + s) as MessageKey;
  }

  protected langKey(l: ExplainLang): MessageKey {
    return ('ai.lang.' + l) as MessageKey;
  }

  /** True/false answers come back as "true"/"false": show them in the UI language. */
  protected displayAnswer(a: string | null): string {
    if (a === 'true') return this.i18n.t('drill.true');
    if (a === 'false') return this.i18n.t('drill.false');
    return a ?? '';
  }

  /** Splits a gap sentence around ___ so the input sits inline. */
  protected gapParts(q: string): [string, string] {
    const i = q.indexOf('___');
    return i < 0 ? [q, ''] : [q.slice(0, i), q.slice(i + 3)];
  }
}

function answered(item: PracticeItem, a: PracticeAnswer | undefined): boolean {
  if (!a) return false;
  switch (item.type) {
    case 'MULTIPLE_CHOICE':
      return a.choice !== undefined && a.choice !== null;
    case 'FILL_BLANK':
      return !!a.text?.trim();
    case 'TRUE_FALSE':
      return a.value !== undefined && a.value !== null;
    default:
      return true;
  }
}
