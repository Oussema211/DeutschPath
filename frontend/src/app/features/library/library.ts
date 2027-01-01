import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import type { Cefr } from '../../core/api/models';
import { AuthService } from '../../core/auth/auth.service';
import { I18nService } from '../../core/i18n/i18n.service';
import type { MessageKey } from '../../core/i18n/messages.fr';
import { safeStorage } from '../../core/storage/safe-storage';
import { Button } from '../../design-system/button/button';
import { EmptyState } from '../../design-system/empty-state/empty-state';
import { Icon } from '../../design-system/icon/icon';
import type { IconName } from '../../design-system/icon/icon.registry';
import { SOURCES, fitsLevel, fold, type Source, type SourceKind } from './sources';

type KindFilter = SourceKind | 'all' | 'saved';

const KIND_ICON: Record<SourceKind, IconName> = {
  course: 'graduation-cap',
  listen: 'ear',
  read: 'book-open',
  grammar: 'puzzle',
  dictionary: 'languages',
  exam: 'trophy',
  life: 'map',
};

/** Curated external sources, filtered by level, type and text. */
@Component({
  selector: 'dp-library',
  imports: [Button, EmptyState, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: '../student/student.css',
  styles: `
    .lb-filters { display: grid; gap: 14px; }
    .lb-group { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; margin: 0; padding: 0; border: 0; }
    .lb-group legend { float: inline-start; min-width: 64px; padding: 0; color: var(--muted); font-size: var(--text-small); font-weight: 650; }
    .lb-chip { min-height: 40px; padding: 0 14px; border: 1px solid var(--line-strong); border-radius: var(--radius-full);
      background: var(--surface); color: var(--ink); font: inherit; font-size: var(--text-small); font-weight: 600; cursor: pointer; }
    .lb-chip[aria-pressed='true'] { background: var(--ink); border-color: var(--ink); color: var(--paper); }
    .lb-chip:focus-visible, .lb-save:focus-visible { outline: none; box-shadow: var(--focus-ring); }
    .lb-top { display: flex; align-items: flex-start; gap: 10px; }
    .lb-top h2 { flex: 1; margin: 0; font-size: var(--text-title); font-weight: 700; overflow-wrap: anywhere; }
    .lb-save { display: grid; place-items: center; width: 44px; height: 44px; margin: -8px; flex-shrink: 0; border: 0; border-radius: 50%; background: none; color: var(--muted); cursor: pointer; }
    .lb-save[aria-pressed='true'] { color: var(--primary); }
    .lb-meta { display: flex; align-items: center; gap: 8px; color: var(--muted); font-size: var(--text-small); }
    .st-card p { margin: 0; }
  `,
  template: `
    <div class="dp-container st-page">
      <header class="st-head">
        <div>
          <p class="dp-eyebrow">{{ i18n.t('nav.library') }}</p>
          <h1 class="dp-h1">{{ i18n.t('lib.title') }}</h1>
          <p class="st-lede">{{ i18n.t('lib.lede') }}</p>
        </div>
      </header>

      <div class="lb-filters">
        <input class="dp-input" type="search" autocomplete="off" [value]="query()" (input)="query.set($any($event.target).value)"
          [placeholder]="i18n.t('lib.search')" [attr.aria-label]="i18n.t('lib.search')" />
        <fieldset class="lb-group">
          <legend>{{ i18n.t('lib.level') }}</legend>
          <button type="button" class="lb-chip" [attr.aria-pressed]="!level()" (click)="level.set(null)">{{ i18n.t('lib.allLevels') }}</button>
          @for (l of levels; track l) {
            <button type="button" class="lb-chip" [attr.aria-pressed]="level() === l" (click)="level.set(l)">{{ l }}</button>
          }
        </fieldset>
        <fieldset class="lb-group">
          <legend>{{ i18n.t('lib.kind') }}</legend>
          @for (k of kinds; track k) {
            <button type="button" class="lb-chip" [attr.aria-pressed]="kind() === k" (click)="kind.set(k)">{{ kindLabel(k) }}</button>
          }
        </fieldset>
        <p class="dp-muted m-0 text-sm" role="status">{{ i18n.t('lib.count', { n: shown().length }) }}</p>
      </div>

      @if (shown().length) {
        <div class="st-grid">
          @for (s of shown(); track s.id) {
            <article class="dp-card st-card">
              <div class="lb-top">
                <h2 dir="auto">{{ s.name }}</h2>
                <button type="button" class="lb-save" [attr.aria-pressed]="saved().has(s.id)" (click)="toggle(s.id)"
                  [attr.aria-label]="i18n.t('lib.save', { name: s.name })">
                  <dp-icon [name]="saved().has(s.id) ? 'bookmark-check' : 'bookmark'" [size]="20" />
                </button>
              </div>
              <span class="lb-meta"><dp-icon [name]="icon(s)" [size]="16" />{{ kindLabel(s.kind) }} · <bdi>{{ s.from === s.to ? s.from : s.from + '–' + s.to }}</bdi></span>
              <p>{{ s.text[i18n.locale()] }}</p>
              <a dpButton variant="secondary" size="sm" [href]="s.url" target="_blank" rel="noopener noreferrer" trailingIcon="external-link">
                {{ i18n.t('lib.open') }}<span class="dp-sr-only"> {{ s.name }} ({{ i18n.t('search.newTab') }})</span>
              </a>
            </article>
          }
        </div>
      } @else {
        <div class="dp-card">
          <dp-empty-state [title]="i18n.t('lib.empty')" [message]="i18n.t('lib.emptyHint')">
            <button type="button" dpButton dpEmptyAction variant="secondary" (click)="reset()">{{ i18n.t('lib.reset') }}</button>
          </dp-empty-state>
        </div>
      }
      <p class="dp-muted m-0 text-sm">{{ i18n.t('lib.note') }}</p>
    </div>
  `,
})
export class LibraryPage {
  protected readonly i18n = inject(I18nService);
  private readonly storageKey = `dp.library.saved.${inject(AuthService).user()?.id ?? 'anon'}`;

  protected readonly levels: readonly Cefr[] = ['A0', 'A1', 'A2', 'B1', 'B2'];
  protected readonly kinds: readonly KindFilter[] = [
    'all', 'saved', 'course', 'listen', 'read', 'grammar', 'dictionary', 'exam', 'life',
  ];
  protected readonly query = signal('');
  /** ?level=A2 (from a lesson) opens the library already filtered. */
  protected readonly level = signal<Cefr | null>(
    this.levels.find((l) => l === inject(ActivatedRoute).snapshot.queryParamMap.get('level')) ?? null,
  );
  protected readonly kind = signal<KindFilter>('all');
  protected readonly saved = signal<ReadonlySet<string>>(this.readSaved());

  protected readonly shown = computed(() => {
    const q = fold(this.query());
    const level = this.level();
    const kind = this.kind();
    return SOURCES.filter(
      (s) =>
        (!level || fitsLevel(s, level)) &&
        (kind === 'all' || (kind === 'saved' ? this.saved().has(s.id) : s.kind === kind)) &&
        (!q || fold(`${s.name} ${s.text[this.i18n.locale()]}`).includes(q)),
    );
  });

  protected kindLabel(k: KindFilter): string {
    return this.i18n.t(`lib.kind.${k}` as MessageKey);
  }
  protected icon(s: Source): IconName {
    return KIND_ICON[s.kind];
  }

  protected toggle(id: string): void {
    const next = new Set(this.saved());
    if (!next.delete(id)) next.add(id);
    this.saved.set(next);
    safeStorage.set(this.storageKey, JSON.stringify([...next]));
  }

  protected reset(): void {
    this.query.set('');
    this.level.set(null);
    this.kind.set('all');
  }

  private readSaved(): ReadonlySet<string> {
    try {
      const ids: unknown = JSON.parse(safeStorage.get(this.storageKey) ?? '[]');
      return new Set(Array.isArray(ids) ? ids.filter((i): i is string => typeof i === 'string') : []);
    } catch {
      return new Set();
    }
  }
}
