import { HttpBackend, HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, catchError, finalize, firstValueFrom, map, of, shareReplay, tap } from 'rxjs';
import { environment } from '../../../environments/environment';
import type { AuthResponse, Role, SessionUser } from '../api/models';

export type AuthStatus = 'unknown' | 'authenticated' | 'anonymous';

export interface RegisterRequest {
  email: string;
  password: string;
  displayName: string;
}

/**
 * Session management.
 *  - The access token lives ONLY in memory (never localStorage), so XSS cannot read a persisted token.
 *  - Persistence across reloads comes from the HttpOnly refresh cookie: on startup we call
 *    /auth/refresh to restore the session silently.
 *  - Refresh is single-flight: concurrent 401s share one refresh request.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  // HttpBackend bypasses interceptors, so auth calls never recurse into the refresh logic.
  private readonly http = new HttpClient(inject(HttpBackend));
  private readonly router = inject(Router);
  private readonly api = environment.apiBaseUrl;

  private readonly token = signal<string | null>(null);
  private readonly _user = signal<SessionUser | null>(null);
  private readonly _status = signal<AuthStatus>('unknown');
  private refreshInFlight: Observable<string | null> | null = null;
  private restorePromise: Promise<void> | null = null;

  readonly user = this._user.asReadonly();
  readonly status = this._status.asReadonly();
  readonly isAuthenticated = computed(() => this._status() === 'authenticated');

  accessToken(): string | null {
    return this.token();
  }

  hasRole(...roles: Role[]): boolean {
    const u = this._user();
    return !!u && roles.some((r) => u.roles.includes(r));
  }

  /** Resolves once the initial session restore has finished (guards await this). */
  ensureRestored(): Promise<void> {
    if (this._status() !== 'unknown') return Promise.resolve();
    this.restorePromise ??= firstValueFrom(this.refresh()).then(() => undefined);
    return this.restorePromise;
  }

  login(email: string, password: string): Observable<SessionUser> {
    return this.http
      .post<AuthResponse>(`${this.api}/auth/login`, { email, password }, { withCredentials: true })
      .pipe(map((res) => this.accept(res)));
  }

  register(body: RegisterRequest): Observable<SessionUser> {
    return this.http
      .post<AuthResponse>(`${this.api}/auth/register`, body, { withCredentials: true })
      .pipe(map((res) => this.accept(res)));
  }

  /** Returns the new access token, or null when the session cannot be refreshed. */
  refresh(): Observable<string | null> {
    if (!this.refreshInFlight) {
      this.refreshInFlight = this.http
        .post<AuthResponse | null>(`${this.api}/auth/refresh`, {}, { withCredentials: true })
        .pipe(
          map((res) => {
            if (!res) {
              this.clear(); // 204: no session cookie
              return null;
            }
            this.accept(res);
            return res.accessToken;
          }),
          catchError(() => {
            this.clear();
            return of(null);
          }),
          finalize(() => (this.refreshInFlight = null)),
          shareReplay(1),
        );
    }
    return this.refreshInFlight;
  }

  logout(): Observable<void> {
    return this.http.post<void>(`${this.api}/auth/logout`, {}, { withCredentials: true }).pipe(
      catchError(() => of(undefined)),
      tap(() => {
        this.clear();
        void this.router.navigateByUrl('/login');
      }),
      map(() => undefined),
    );
  }

  /** Session ended server-side (refresh failed): clear and send the user to sign in. */
  expire(returnUrl?: string): void {
    this.clear();
    void this.router.navigate(['/login'], { queryParams: returnUrl ? { returnUrl } : {} });
  }

  /** Keeps the cached session user in sync after onboarding / profile changes. */
  patchUser(patch: Partial<SessionUser>): void {
    const u = this._user();
    if (u) this._user.set({ ...u, ...patch });
  }

  private accept(res: AuthResponse): SessionUser {
    this.token.set(res.accessToken);
    this._user.set(res.user);
    this._status.set('authenticated');
    return res.user;
  }

  private clear(): void {
    this.token.set(null);
    this._user.set(null);
    this._status.set('anonymous');
  }
}
