import { DestroyRef, inject, signal } from '@angular/core';
import { Observable, Subscription } from 'rxjs';
import { ApiError, toApiError } from '../core/api/api-error';

/** Loading / data / error state for one API call, with reload. Use inside an injection context. */
export interface Loader<T> {
  readonly data: () => T | undefined;
  readonly error: () => ApiError | null;
  readonly loading: () => boolean;
  reload(): void;
  set(value: T): void;
}

export function createLoader<T>(
  source: () => Observable<T>,
  opts: { immediate?: boolean } = {},
): Loader<T> {
  const data = signal<T | undefined>(undefined);
  const error = signal<ApiError | null>(null);
  const loading = signal(false);
  let sub: Subscription | undefined;
  inject(DestroyRef).onDestroy(() => sub?.unsubscribe());

  const reload = () => {
    sub?.unsubscribe();
    loading.set(true);
    error.set(null);
    sub = source().subscribe({
      next: (v) => {
        data.set(v);
        loading.set(false);
      },
      error: (e: unknown) => {
        error.set(toApiError(e));
        loading.set(false);
      },
    });
  };
  if (opts.immediate !== false) reload();
  return {
    data: data.asReadonly(),
    error: error.asReadonly(),
    loading: loading.asReadonly(),
    reload,
    set: (v) => data.set(v),
  };
}
