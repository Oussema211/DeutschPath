import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  computed,
  effect,
  inject,
  input,
  signal,
  viewChild,
} from '@angular/core';
import { Router } from '@angular/router';
import { forkJoin, map } from 'rxjs';
import { ProfileApi, TutorApi } from '../../core/api/apis';
import { toApiError } from '../../core/api/api-error';
import type { TutorConversation, TutorMessage, TutorStatus } from '../../core/api/models';
import { I18nService } from '../../core/i18n/i18n.service';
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

  protected readonly i18n = inject(I18nService);
  private readonly api = inject(TutorApi);
  private readonly profile = inject(ProfileApi);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);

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
  protected readonly confirmDelete = signal(false);
  protected readonly script = signal<'ARABIC' | 'LATIN'>('ARABIC');

  protected readonly maxChars = 1500;
  protected readonly current = computed(
    () => this.conversations().find((x) => x.id === this.c()) ?? null,
  );
  protected readonly available = computed(() => !!this.status()?.available);
  protected readonly canSend = computed(
    () =>
      this.available() &&
      !!this.c() &&
      !this.sending() &&
      this.draft().trim().length > 0 &&
      this.draft().length <= this.maxChars &&
      (this.status()?.remainingToday ?? 0) > 0,
  );
  protected readonly tutorLang = computed<SegmentLang>(() =>
    this.script() === 'LATIN' ? 'fr' : 'ar',
  );

  private readonly thread = viewChild<ElementRef<HTMLElement>>('thread');

  constructor() {
    effect(() => {
      const d = this.boot.data();
      if (!d) return;
      this.status.set(d.status);
      this.conversations.set(d.conversations);
      this.script.set(d.derjaScript);
    });
    effect(() => {
      const id = this.c();
      this.confirmDelete.set(false);
      if (id) this.loadMessages(id);
      else this.messages.set([]);
    });
  }

  protected open(id: string): void {
    void this.router.navigate([], { queryParams: { c: id } });
  }

  protected backToList(): void {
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

  protected onKeydown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && !event.shiftKey && !event.isComposing) {
      event.preventDefault();
      this.send();
    }
  }

  protected send(): void {
    const id = this.c();
    const text = this.draft().trim();
    if (!id || !this.canSend()) return;
    this.sending.set(true);
    this.pending.set(text);
    this.draft.set('');
    this.scrollDown();
    this.api.send(id, text).subscribe({
      next: (ex) => {
        this.sending.set(false);
        this.pending.set(null);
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
      },
      error: (e: unknown) => {
        this.sending.set(false);
        this.pending.set(null);
        this.draft.set(text); // never lose what the student wrote
        const err = toApiError(e);
        if (err.code === 'TUTOR_UNAVAILABLE')
          this.status.update((s) => (s ? { ...s, available: false } : s));
        else if (err.code === 'TUTOR_QUOTA_EXCEEDED') {
          this.status.update((s) => (s ? { ...s, remainingToday: 0 } : s));
          this.toast.error(this.i18n.t('tutor.quota'));
        } else if (err.code === 'TUTOR_BUDGET_EXHAUSTED')
          this.toast.error(this.i18n.t('tutor.budget'));
        else
          this.toast.error(
            err.status === 0 ? this.i18n.t('error.offlineBody') : this.i18n.t('tutor.failed'),
          );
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

  private scrollDown(): void {
    setTimeout(() => {
      const el = this.thread()?.nativeElement;
      if (el) el.scrollTop = el.scrollHeight;
    });
  }
}
