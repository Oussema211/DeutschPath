import { DOCUMENT } from '@angular/common';
import { DestroyRef, Injectable, computed, effect, inject, signal } from '@angular/core';
import { safeStorage } from '../storage/safe-storage';

export type ThemePreference = 'system' | 'light' | 'dark';
export type ResolvedTheme = 'light' | 'dark';

const STORAGE_KEY = 'dp.theme';

function isPreference(value: unknown): value is ThemePreference {
  return value === 'system' || value === 'light' || value === 'dark';
}

@Injectable({ providedIn: 'root' })
export class ThemeService {
  private readonly document = inject(DOCUMENT);
  private readonly media = this.document.defaultView?.matchMedia?.('(prefers-color-scheme: dark)');
  private readonly systemDark = signal(this.media?.matches ?? false);

  readonly preference = signal<ThemePreference>(this.readStored());
  readonly resolved = computed<ResolvedTheme>(() => {
    const pref = this.preference();
    if (pref === 'system') return this.systemDark() ? 'dark' : 'light';
    return pref;
  });

  constructor() {
    const onChange = (e: MediaQueryListEvent) => this.systemDark.set(e.matches);
    this.media?.addEventListener?.('change', onChange);
    inject(DestroyRef).onDestroy(() => this.media?.removeEventListener?.('change', onChange));

    effect(() => {
      const root = this.document.documentElement;
      root.dataset['theme'] = this.resolved();
      this.document
        .querySelector('meta[name="theme-color"]')
        ?.setAttribute('content', this.resolved() === 'dark' ? '#0b1024' : '#fbf8f2');
    });
  }

  setPreference(pref: ThemePreference): void {
    this.preference.set(pref);
    if (pref === 'system') safeStorage.remove(STORAGE_KEY);
    else safeStorage.set(STORAGE_KEY, pref);
  }

  toggle(): void {
    this.setPreference(this.resolved() === 'dark' ? 'light' : 'dark');
  }

  private readStored(): ThemePreference {
    const stored = safeStorage.get(STORAGE_KEY);
    return isPreference(stored) ? stored : 'system';
  }
}
