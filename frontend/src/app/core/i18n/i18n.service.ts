import { DOCUMENT } from '@angular/common';
import { Injectable, Pipe, PipeTransform, computed, effect, inject, signal } from '@angular/core';
import { safeStorage } from '../storage/safe-storage';
import { ar } from './messages.ar';
import { en } from './messages.en';
import { fr, type MessageKey, type Messages } from './messages.fr';

export type Locale = 'fr' | 'en' | 'ar';

export const LOCALES: readonly { code: Locale; label: string; dir: 'ltr' | 'rtl' }[] = [
  { code: 'fr', label: 'Français', dir: 'ltr' },
  { code: 'ar', label: 'العربية (تونسي)', dir: 'rtl' },
  { code: 'en', label: 'English', dir: 'ltr' },
];

const DICTIONARIES: Record<Locale, Messages> = { fr, en, ar };
const STORAGE_KEY = 'dp.locale';

export type MessageParams = Record<string, string | number>;

function isLocale(value: unknown): value is Locale {
  return value === 'fr' || value === 'en' || value === 'ar';
}

@Injectable({ providedIn: 'root' })
export class I18nService {
  private readonly document = inject(DOCUMENT);

  readonly locale = signal<Locale>(this.readStored());
  readonly dir = computed(() => (this.locale() === 'ar' ? 'rtl' : 'ltr'));
  private readonly dict = computed(() => DICTIONARIES[this.locale()]);

  constructor() {
    effect(() => {
      const html = this.document.documentElement;
      html.lang = this.locale();
      html.dir = this.dir();
    });
  }

  setLocale(locale: Locale): void {
    this.locale.set(locale);
    safeStorage.set(STORAGE_KEY, locale);
  }

  /** Reactive: reading inside a template/computed re-evaluates when the locale changes. */
  t(key: MessageKey, params?: MessageParams): string {
    const template = this.dict()[key] ?? fr[key] ?? key;
    if (!params) return template;
    return template.replace(/\{(\w+)\}/g, (match, name: string) =>
      name in params ? String(params[name]) : match,
    );
  }

  /** Locale-aware number formatting (Arabic UI keeps Western digits, standard in Tunisia). */
  formatNumber(value: number, options?: Intl.NumberFormatOptions): string {
    const tag = this.locale() === 'ar' ? 'ar-TN-u-nu-latn' : this.locale();
    return new Intl.NumberFormat(tag, options).format(value);
  }

  private readStored(): Locale {
    const stored = safeStorage.get(STORAGE_KEY);
    if (isLocale(stored)) return stored;
    const nav = globalThis.navigator?.language?.slice(0, 2);
    return isLocale(nav) ? nav : 'fr';
  }
}

/** `{{ 'nav.today' | t }}` — impure so it follows locale changes; lookup is O(1). */
@Pipe({ name: 't', pure: false })
export class TranslatePipe implements PipeTransform {
  private readonly i18n = inject(I18nService);
  transform(key: MessageKey, params?: MessageParams): string {
    return this.i18n.t(key, params);
  }
}
