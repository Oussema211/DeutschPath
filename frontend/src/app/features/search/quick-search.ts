import { ChangeDetectionStrategy, Component, ElementRef, computed, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { catchError, map, of, startWith, switchMap, timer } from 'rxjs';
import { ProgressApi } from '../../core/api/apis';
import type { SearchResults } from '../../core/api/models';
import { I18nService } from '../../core/i18n/i18n.service';
import type { MessageKey } from '../../core/i18n/messages.fr';
import { Icon } from '../../design-system/icon/icon';
import type { IconName } from '../../design-system/icon/icon.registry';
import { SOURCES, fold } from '../library/sources';

const PAGES: { route: string; key: MessageKey; icon: IconName }[] = [
  { route: '/app', key: 'nav.today', icon: 'home' },
  { route: '/app/path', key: 'nav.path', icon: 'map' },
  { route: '/app/practice', key: 'nav.practice', icon: 'dumbbell' },
  { route: '/app/revision', key: 'nav.revision', icon: 'rotate-ccw' },
  { route: '/app/practice/writing', key: 'practice.card.writing.title', icon: 'pen-line' },
  { route: '/app/practice/speaking', key: 'practice.card.speaking.title', icon: 'mic' },
  { route: '/app/practice/drill', key: 'practice.card.drill.title', icon: 'brain' },
  { route: '/app/placement', key: 'practice.card.placement.title', icon: 'target' },
  { route: '/app/games', key: 'nav.games', icon: 'gamepad' },
  { route: '/app/library', key: 'practice.card.library.title', icon: 'library' },
  { route: '/app/tutor', key: 'nav.tutor', icon: 'bot' },
  { route: '/app/progress', key: 'nav.progress', icon: 'bar-chart' },
  { route: '/app/certificates', key: 'nav.certificates', icon: 'trophy' },
  { route: '/app/subscription', key: 'nav.subscription', icon: 'key' },
  { route: '/app/profile', key: 'nav.profile', icon: 'user' },
];

type CourseState = { q: string; status: 'idle' | 'loading' | 'error' | 'done'; results: SearchResults };
const NONE: SearchResults = { lessons: [], words: [] };

/** Search button + dialog (Ctrl/⌘ K): pages, lessons, course words and external sources. */
@Component({
  selector: 'dp-quick-search',
  imports: [Icon, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '(document:keydown)': 'onShortcut($event)' },
  template: `
    <button type="button" class="qs-open" (click)="open()" [attr.aria-label]="i18n.t('search.open')" aria-haspopup="dialog" aria-keyshortcuts="Control+K Meta+K">
      <dp-icon name="search" [size]="19" />
      <span class="qs-open__text">{{ i18n.t('search.open') }}</span>
      <kbd class="qs-open__text">Ctrl K</kbd>
    </button>
    <dialog #dialog class="qs" [attr.aria-label]="i18n.t('search.title')" (click)="onBackdrop($event)" (close)="query.set('')" (keydown)="onKeys($event)">
      <div class="qs-panel">
        <div class="qs-bar">
          <dp-icon name="search" [size]="20" />
          <input #box type="text" inputmode="search" enterkeyhint="go" autocomplete="off" spellcheck="false" maxlength="60" [value]="query()"
            (input)="query.set($any($event.target).value)" [placeholder]="i18n.t('search.placeholder')" [attr.aria-label]="i18n.t('search.title')" />
          <button type="button" class="qs-close" (click)="close()" [attr.aria-label]="i18n.t('common.close')"><dp-icon name="x" [size]="18" /></button>
        </div>
        <div class="qs-results">
          @if (pages().length) {
            <h2>{{ i18n.t('search.pages') }}</h2>
            @for (p of pages(); track p.route) {
              <a class="qs-hit" [routerLink]="p.route" (click)="close()"><dp-icon [name]="p.icon" [size]="18" /><span class="qs-main">{{ i18n.t(p.key) }}</span></a>
            }
          }
          @if (course().results.lessons.length) {
            <h2>{{ i18n.t('search.lessons') }}</h2>
            @for (l of course().results.lessons; track l.id) {
              <a class="qs-hit" [routerLink]="['/app/lessons', l.id]" (click)="close()">
                <dp-icon [name]="l.state === 'LOCKED' ? 'lock' : l.state === 'COMPLETED' ? 'circle-check' : 'book-open'" [size]="18" />
                <span class="qs-main"><span dir="auto">{{ l.title }}</span><small dir="auto">{{ l.moduleTitle }} · {{ i18n.t('time.min', { m: l.estimatedMinutes }) }}@if (l.state === 'LOCKED') { · {{ i18n.t('search.locked') }} }</small></span>
                <span class="qs-level">{{ l.cefr }}</span>
              </a>
            }
          }
          @if (course().results.words.length) {
            <h2>{{ i18n.t('search.words') }}</h2>
            @for (w of course().results.words; track w.id) {
              <a class="qs-hit" [routerLink]="['/app/lessons', w.lessonId]" (click)="close()">
                <dp-icon [name]="w.lessonLocked ? 'lock' : 'languages'" [size]="18" />
                <span class="qs-main"><bdi lang="de">{{ w.article ? w.article + ' ' : '' }}{{ w.german }}</bdi><small dir="auto">{{ translation(w) }}</small></span>
                <span class="qs-level">{{ w.cefr }}</span>
              </a>
            }
          }
          @if (sources().length) {
            <h2>{{ i18n.t('search.sources') }}</h2>
            @for (s of sources(); track s.id) {
              <a class="qs-hit" [href]="s.url" target="_blank" rel="noopener noreferrer" (click)="close()">
                <dp-icon name="external-link" [size]="18" /><span class="qs-main"><bdi>{{ s.name }}</bdi><small>{{ s.text[i18n.locale()] }}</small></span>
                <span class="dp-sr-only">({{ i18n.t('search.newTab') }})</span>
              </a>
            }
          }
          <p class="qs-note" role="status">
            @if (!searching()) { {{ i18n.t('search.hint') }} }
            @else if (course().status === 'error') { {{ i18n.t('search.error') }} }
            @else if (course().status === 'loading') { {{ i18n.t('common.loading') }} }
            @else if (!count()) { {{ i18n.t('search.empty', { q: query().trim() }) }} }
            @else { {{ i18n.t('search.count', { n: count() }) }} }
          </p>
        </div>
      </div>
    </dialog>
  `,
  styles: `
    .qs-open { display: inline-flex; align-items: center; justify-content: center; gap: 8px; min-width: 42px; height: 42px; padding: 0 11px;
      border: 1px solid var(--line); border-radius: var(--radius-full); background: var(--surface); color: var(--ink); font: inherit; font-size: var(--text-small); cursor: pointer; }
    .qs-open:hover { background: var(--surface-2); border-color: var(--line-strong); }
    .qs-open:focus-visible, .qs-close:focus-visible { outline: none; box-shadow: var(--focus-ring); }
    .qs-open__text { display: none; color: var(--muted); }
    kbd { padding: 2px 6px; border: 1px solid var(--line-strong); border-radius: 6px; font: inherit; font-size: 0.6875rem; }
    @media (min-width: 64rem) { .qs-open__text { display: inline; } }
    .qs { width: min(640px, calc(100vw - 24px)); max-width: none; max-height: none; margin: min(12vh, 96px) auto auto; padding: 0; border: 1px solid var(--line);
      border-radius: 20px; background: var(--surface); color: var(--ink); box-shadow: var(--shadow-3); overflow: hidden; }
    .qs::backdrop { background: rgb(8 9 30 / 0.55); }
    .qs-bar { display: flex; align-items: center; gap: 10px; padding: 8px 8px 8px 18px; border-bottom: 1px solid var(--line); color: var(--muted); }
    :host-context([dir='rtl']) .qs-bar { padding: 8px 18px 8px 8px; }
    .qs-bar input { flex: 1; min-width: 0; height: 48px; border: 0; outline: 0; background: none; color: var(--ink); font: inherit; font-size: 1.0625rem; }
    .qs-close { display: grid; place-items: center; width: 44px; height: 44px; border: 0; border-radius: 50%; background: none; color: inherit; cursor: pointer; }
    .qs-results { max-height: min(60vh, 520px); overflow-y: auto; padding: 8px; }
    .qs-results h2 { margin: 10px 12px 4px; color: var(--muted); font-size: 0.75rem; font-weight: 700; }
    .qs-hit { display: flex; align-items: center; gap: 12px; min-height: 46px; padding: 6px 12px; border-radius: 12px; color: var(--ink); text-decoration: none; }
    .qs-hit dp-icon { flex-shrink: 0; color: var(--muted); }
    .qs-hit:hover { background: var(--surface-2); }
    .qs-hit:focus-visible { outline: none; background: var(--primary-soft); box-shadow: inset 0 0 0 2px var(--primary); }
    .qs-main { display: grid; flex: 1; min-width: 0; font-weight: 600; }
    .qs-main > * { justify-self: start; max-width: 100%; }
    .qs-main small { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--muted); font-size: 0.8125rem; font-weight: 400; }
    .qs-level { color: var(--muted); font-size: 0.75rem; font-weight: 700; }
    .qs-note { margin: 8px 12px; color: var(--muted); font-size: var(--text-small); }
  `,
})
export class QuickSearch {
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(ProgressApi);
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  private readonly box = viewChild.required<ElementRef<HTMLInputElement>>('box');

  protected readonly query = signal('');
  private readonly folded = computed(() => fold(this.query()));
  protected readonly searching = computed(() => this.folded().length >= 2);
  protected readonly course = signal<CourseState>({ q: '', status: 'idle', results: NONE });

  protected readonly pages = computed(() =>
    this.searching() ? PAGES.filter((p) => fold(this.i18n.t(p.key)).includes(this.folded())) : PAGES.slice(0, 5),
  );
  protected readonly sources = computed(() =>
    this.searching()
      ? SOURCES.filter((s) => fold(`${s.name} ${s.text[this.i18n.locale()]}`).includes(this.folded())).slice(0, 4)
      : [],
  );
  protected readonly count = computed(
    () => this.pages().length + this.sources().length + this.course().results.lessons.length + this.course().results.words.length,
  );

  constructor() {
    toObservable(this.folded)
      .pipe(
        switchMap((q) => {
          if (q.length < 2) return of<CourseState>({ q, status: 'idle', results: NONE });
          return timer(250).pipe(
            switchMap(() => this.api.search(q)),
            map((results): CourseState => ({ q, status: 'done', results })),
            catchError(() => of<CourseState>({ q, status: 'error', results: NONE })),
            startWith<CourseState>({ q, status: 'loading', results: NONE }),
          );
        }),
        takeUntilDestroyed(),
      )
      .subscribe((s) => this.course.set(s));
  }

  protected translation(w: SearchResults['words'][number]): string {
    const l = this.i18n.locale();
    return (l === 'ar' ? w.translationAr : l === 'en' ? w.translationEn : w.translationFr) ?? w.translationFr ?? '';
  }

  protected open(): void {
    const d = this.dialog().nativeElement;
    if (d.open) return;
    d.showModal();
    this.box().nativeElement.focus();
  }
  protected close(): void {
    this.dialog().nativeElement.close();
  }

  protected onShortcut(e: KeyboardEvent): void {
    if (!(e.ctrlKey || e.metaKey) || e.altKey || e.shiftKey || e.key?.toLowerCase() !== 'k') return;
    e.preventDefault(); // the browser's own search bar
    this.open();
  }

  protected onBackdrop(e: MouseEvent): void {
    if (e.target === this.dialog().nativeElement) this.close();
  }

  /** ↑/↓ move through the results, Enter in the box opens the first one. */
  protected onKeys(e: KeyboardEvent): void {
    const hits = [...this.dialog().nativeElement.querySelectorAll<HTMLElement>('.qs-hit')];
    const box = this.box().nativeElement;
    const inBox = e.target === box;
    if (e.key === 'Enter' && inBox && !e.isComposing) {
      e.preventDefault();
      // Wait for the course results, so Enter never opens something the student has not seen.
      if (this.searching() && this.course().status !== 'loading') hits[0]?.click();
    } else if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      e.preventDefault();
      const i = hits.indexOf(e.target as HTMLElement) + (e.key === 'ArrowDown' ? 1 : -1);
      if (i === -1) box.focus();
      else if (i >= 0) hits[Math.min(i, hits.length - 1)]?.focus();
    }
  }
}
