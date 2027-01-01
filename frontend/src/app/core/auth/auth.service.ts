import { HttpBackend, HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, catchError, finalize, firstValueFrom, map, of, shareReplay, tap } from 'rxjs';
import { environment } from '../../../environments/environment';
import type { AuthConfig, AuthResponse, Role, SessionUser } from '../api/models';
import { I18nService } from '../i18n/i18n.service';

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
  private readonly i18n = inject(I18nService);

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
      .post<AuthResponse>(`${this.api}/auth/login`, { email, password }, { withCredentials: true, headers: this.langHeader() })
      .pipe(map((res) => this.accept(res)));
  }

  register(body: RegisterRequest): Observable<SessionUser> {
    return this.session('register', body);
  }

  private configCache: Observable<AuthConfig> | null = null;

  /** Public sign-in options (cached; a failure falls back to "no Google, no delivery"). */
  config(): Observable<AuthConfig> {
    this.configCache ??= this.http.get<AuthConfig>(`${this.api}/auth/config`).pipe(
      catchError(() => {
        this.configCache = null;
        return of<AuthConfig>({ googleClientId: null, emailDelivery: false });
      }),
      shareReplay(1),
    );
    return this.configCache;
  }

  /** Exchanges a Google Identity Services credential (ID token) for a session. */
  loginWithGoogle(credential: string): Observable<SessionUser> {
    return this.session('google', { credential });
  }

  /** Link token from the email, or email + 6-digit code. */
  confirmEmail(body: { token?: string; email?: string; code?: string }): Observable<SessionUser> {
    return this.session('confirm-email', body);
  }

  loginWithCode(body: { token?: string; email?: string; code?: string }): Observable<SessionUser> {
    return this.session('login-with-code', body);
  }

  resetPassword(token: string, password: string): Observable<SessionUser> {
    return this.session('reset-password', { token, password });
  }

  requestLoginCode(email: string): Observable<void> {
    return this.sendEmail('request-login-code', email);
  }

  forgotPassword(email: string): Observable<void> {
    return this.sendEmail('forgot-password', email);
  }

  resendConfirmation(email: string): Observable<void> {
    return this.sendEmail('resend-confirmation', email);
  }

  /** Signed-in: change the password (or set the first one on a Google account). */
  changePassword(newPassword: string, currentPassword?: string): Observable<SessionUser> {
    const token = this.token();
    return this.http
      .post<AuthResponse>(
        `${this.api}/auth/change-password`,
        { newPassword, ...(currentPassword ? { currentPassword } : {}) },
        {
          withCredentials: true,
          headers: token ? { Authorization: `Bearer ${token}` } : {},
        },
      )
      .pipe(map((res) => this.accept(res)));
  }

  private session(path: string, body: unknown): Observable<SessionUser> {
    return this.http
      .post<AuthResponse>(`${this.api}/auth/${path}`, body, { withCredentials: true, headers: this.langHeader() })
      .pipe(map((res) => this.accept(res)));
  }

  private sendEmail(path: string, email: string): Observable<void> {
    return this.http
      .post(`${this.api}/auth/${path}`, { email }, { headers: this.langHeader() })
      .pipe(map(() => undefined));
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

  /** The account no longer exists (the server already cleared the cookie). */
  accountDeleted(): void {
    this.clear();
    void this.router.navigateByUrl('/');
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

  /** Interface language of this visitor: a new account is created in it, emails are sent in it. */
  private langHeader(): Record<string, string> {
    return { 'X-DP-Lang': this.i18n.locale() };
  }

  private accept(res: AuthResponse): SessionUser {
    this.token.set(res.accessToken);
    this._user.set(res.user);
    // The account language wins after sign-in, on every device, until the student changes it.
    const lang = res.user.uiLocale;
    if (lang && lang !== this.i18n.locale()) this.i18n.setLocale(lang);
    this._status.set('authenticated');
    return res.user;
  }

  private clear(): void {
    this.token.set(null);
    this._user.set(null);
    this._status.set('anonymous');
  }
}
