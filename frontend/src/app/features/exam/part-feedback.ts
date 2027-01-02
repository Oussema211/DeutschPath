import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import type { ExamEvaluation } from '../../core/api/mock-exam-api';
import { I18nService } from '../../core/i18n/i18n.service';
import type { MessageKey } from '../../core/i18n/messages.fr';
import { Badge } from '../../design-system/badge/badge';
import { Icon } from '../../design-system/icon/icon';

/** Result of one written or spoken part: points per criterion, mistakes with reasons, better version. */
@Component({
  selector: 'dp-part-feedback',
  imports: [Badge, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['../practice/practice.css', './exam.css'],
  template: `
    @let e = evaluation();
    <section class="mx-part" aria-live="polite">
      <div class="pr-row">
        <dp-badge [tone]="e.percent >= 60 ? 'success' : 'warning'">{{ i18n.t('mock.partScore', { n: points(), max: max() }) }}</dp-badge>
        <span class="pr-muted">{{ i18n.t(by()) }}</span>
      </div>
      @if (criteria().length) {
        <div class="pr-criteria">
          @for (c of criteria(); track c.label) {
            <div class="pr-criterion"><span class="pr-muted">{{ i18n.t(c.label) }}</span><strong class="dp-num">{{ c.score }} / 5</strong></div>
          }
        </div>
      }
      @if (comment()) { <p class="m-0" dir="auto">{{ comment() }}</p> }
      @if (e.speaking; as s) {
        <div class="mx-model"><span class="pr-muted">{{ i18n.t('speaking.transcript') }}</span><p dir="ltr" lang="de">{{ s.transcript }}</p></div>
        @for (i of s.pronunciationIssues; track $index) {
          <div class="pr-fix">
            <strong dir="ltr" lang="de">{{ i.word }}</strong>
            <p class="pr-feedback" dir="auto">{{ i.problem }} {{ i.tip }}</p>
          </div>
        }
      }
      @for (m of mistakes(); track $index) {
        <div class="pr-fix">
          <div class="pr-fix__pair" dir="ltr" lang="de">
            <span class="pr-del">{{ m.original }}</span><dp-icon name="arrow-right" [size]="16" /><span class="pr-ins">{{ m.correction }}</span>
          </div>
          <p class="pr-feedback" dir="auto">{{ m.explanation }}</p>
        </div>
      }
      @if (e.writing?.improvedVersion) {
        <div class="mx-model">
          <span class="pr-muted">{{ i18n.t('mock.improved') }}</span>
          <p class="mx-text" dir="ltr" lang="de">{{ e.writing!.improvedVersion }}</p>
        </div>
      }
    </section>
  `,
})
export class PartFeedback {
  readonly evaluation = input.required<ExamEvaluation>();
  /** Points of this part in the module (of 100). */
  readonly max = input.required<number>();
  protected readonly i18n = inject(I18nService);

  protected readonly points = computed(() => Math.round((this.max() * this.evaluation().percent) / 100));
  protected readonly by = computed(() => ('mock.by.' + this.evaluation().by) as MessageKey);
  protected readonly comment = computed(() => this.evaluation().writing?.overallComment ?? this.evaluation().speaking?.overallComment);
  protected readonly mistakes = computed(() => this.evaluation().writing?.errors ?? this.evaluation().speaking?.grammarErrors ?? []);
  protected readonly criteria = computed(() => {
    const e = this.evaluation();
    const w = e.writing?.scores;
    const s = e.speaking;
    const list: [MessageKey, number | null | undefined][] = w
      ? [
          ['writing.criteria.taskCompletion', w.taskCompletion],
          ['writing.criteria.structure', w.structure],
          ['writing.criteria.vocabulary', w.vocabulary],
          ['writing.criteria.grammar', w.grammar],
          ['writing.criteria.spelling', w.spelling],
        ]
      : s
        ? [
            ['speaking.task', s.taskCompletion],
            ['speaking.fluency', s.fluencyScore],
            ['speaking.pronunciation', s.pronunciationScore],
            ['speaking.grammar', s.grammarScore],
          ]
        : [
            ['mock.crit.task', e.scores?.[0]],
            ['mock.crit.structure', e.scores?.[1]],
            ['mock.crit.vocabulary', e.scores?.[2]],
            ['mock.crit.grammar', e.scores?.[3]],
          ];
    return list.filter(([, v]) => v !== null && v !== undefined).map(([label, score]) => ({ label, score }));
  });
}
