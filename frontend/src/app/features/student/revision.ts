import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { forkJoin, map } from 'rxjs';
import { ExerciseApi, ProgressApi, VocabularyApi } from '../../core/api/apis';
import type { Rating, RevisionView, VocabCard } from '../../core/api/models';
import { I18nService } from '../../core/i18n/i18n.service';
import type { MessageKey } from '../../core/i18n/messages.fr';
import { Badge, GenderTag } from '../../design-system/badge/badge';
import { Button } from '../../design-system/button/button';
import { EmptyState } from '../../design-system/empty-state/empty-state';
import { Icon } from '../../design-system/icon/icon';
import { IllusCardsDone } from '../../design-system/illustrations/illustrations';
import { ProgressBar } from '../../design-system/progress/progress';
import { ToastService } from '../../design-system/toast/toast';
import { RelativeTimePipe } from '../../shared/formatting';
import { createLoader } from '../../shared/loader';
import { PageState } from '../../shared/page-state';

interface RevisionData {
  overview: RevisionView;
  due: VocabCard[];
}

const RATINGS: { value: Rating; key: MessageKey; tone: string }[] = [
  { value: 'AGAIN', key: 'rev.rate.again', tone: 'again' },
  { value: 'HARD', key: 'rev.rate.hard', tone: 'hard' },
  { value: 'GOOD', key: 'rev.rate.good', tone: 'good' },
  { value: 'EASY', key: 'rev.rate.easy', tone: 'easy' },
];

@Component({
  selector: 'dp-revision',
  imports: [
    RouterLink,
    Badge,
    GenderTag,
    Button,
    EmptyState,
    Icon,
    IllusCardsDone,
    ProgressBar,
    RelativeTimePipe,
    PageState,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './revision.html',
  styleUrls: ['./student.css', './revision.css'],
})
export class RevisionPage {
  protected readonly i18n = inject(I18nService);
  private readonly progress = inject(ProgressApi);
  private readonly vocab = inject(VocabularyApi);
  private readonly toast = inject(ToastService);

  protected readonly state = createLoader<RevisionData>(() =>
    forkJoin({ overview: this.progress.revision(), due: this.vocab.due(30) }).pipe(
      map((v) => ({ overview: v.overview, due: v.due.items })),
    ),
  );

  protected readonly ratings = RATINGS;
  /** Waiting mixed questions; null while unknown (the card then shows no number). */
  protected readonly mixDue = signal<number | null>(null);

  constructor() {
    inject(ExerciseApi)
      .review(1)
      .pipe(takeUntilDestroyed())
      .subscribe({ next: (r) => this.mixDue.set(r.due), error: () => undefined });
  }

  // Session state
  protected readonly sessionId = signal<string | null>(null);
  protected readonly queue = signal<VocabCard[]>([]);
  protected readonly index = signal(0);
  protected readonly revealed = signal(false);
  protected readonly reviewing = signal(false);
  protected readonly reviewed = signal(0);
  protected readonly known = signal(0);
  protected readonly finished = signal(false);

  protected readonly card = computed(() => this.queue()[this.index()] ?? null);
  protected readonly inSession = computed(() => this.sessionId() !== null && !this.finished());

  protected start(): void {
    const due = this.state.data()?.due ?? [];
    if (!due.length) return;
    this.vocab.startSession().subscribe({
      next: (s) => {
        this.sessionId.set(s.id);
        this.queue.set(due);
        this.index.set(0);
        this.reviewed.set(0);
        this.known.set(0);
        this.revealed.set(false);
        this.finished.set(false);
      },
      error: () => this.toast.error(this.i18n.t('error.genericBody')),
    });
  }

  protected rate(rating: Rating): void {
    const card = this.card();
    const session = this.sessionId();
    if (!card || !session || this.reviewing()) return;
    this.reviewing.set(true);
    this.vocab.review(card.itemId, rating, session).subscribe({
      next: () => {
        this.reviewing.set(false);
        this.reviewed.update((n) => n + 1);
        if (rating !== 'AGAIN') this.known.update((n) => n + 1);
        this.revealed.set(false);
        if (this.index() < this.queue().length - 1) this.index.update((i) => i + 1);
        else this.finish();
      },
      error: () => {
        this.reviewing.set(false);
        this.toast.error(this.i18n.t('error.genericBody'));
      },
    });
  }

  protected finish(): void {
    const session = this.sessionId();
    if (!session) return;
    this.vocab.finishSession(session).subscribe({
      next: () => {
        this.finished.set(true);
        this.state.reload();
      },
      error: () => this.toast.error(this.i18n.t('error.genericBody')),
    });
  }

  protected close(): void {
    this.sessionId.set(null);
    this.finished.set(false);
  }

  protected translation(c: VocabCard): string {
    const l = this.i18n.locale();
    if (l === 'ar' && c.translationAr) return c.translationAr;
    if (l === 'en' && c.translationEn) return c.translationEn;
    return c.translationFr;
  }
}
