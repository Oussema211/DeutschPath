import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import {
  ActivatedRouteSnapshot,
  Router,
  RouterStateSnapshot,
  UrlTree,
  provideRouter,
} from '@angular/router';
import type { AuthResponse } from '../api/models';
import { authInterceptor } from './auth.interceptor';
import { AuthService } from './auth.service';
import { authGuard, guestGuard, onboardedGuard, roleGuard } from './guards';

const session = (
  token = 'access-1',
  onboarded = true,
  roles: string[] = ['STUDENT'],
): AuthResponse =>
  ({
    accessToken: token,
    tokenType: 'Bearer',
    expiresAt: new Date(Date.now() + 900_000).toISOString(),
    user: { id: 'u1', email: 'a@b.tn', displayName: 'Lina', roles, onboardingCompleted: onboarded },
  }) as AuthResponse;

function setup() {
  TestBed.configureTestingModule({
    providers: [
      provideRouter([]),
      provideHttpClient(withInterceptors([authInterceptor])),
      provideHttpClientTesting(),
    ],
  });
  return {
    auth: TestBed.inject(AuthService),
    http: TestBed.inject(HttpClient),
    ctrl: TestBed.inject(HttpTestingController),
    router: TestBed.inject(Router),
  };
}

const runGuard = (guard: typeof authGuard, url = '/app') =>
  TestBed.runInInjectionContext(() =>
    guard({} as ActivatedRouteSnapshot, { url } as RouterStateSnapshot),
  ) as Promise<boolean | UrlTree>;

describe('AuthService', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('exchanges a Google credential for a session', () => {
    const { auth, ctrl } = setup();
    auth.loginWithGoogle('google-id-token').subscribe();
    const req = ctrl.expectOne('/api/auth/google');
    expect(req.request.withCredentials).toBe(true);
    expect(req.request.body).toEqual({ credential: 'google-id-token' });
    req.flush(session('g-access'));
    expect(auth.accessToken()).toBe('g-access');
    expect(auth.isAuthenticated()).toBe(true);
  });

  it('caches the public auth config', () => {
    const { auth, ctrl } = setup();
    let id: string | null | undefined;
    auth.config().subscribe((c) => (id = c.googleClientId));
    auth.config().subscribe();
    ctrl.expectOne('/api/auth/config').flush({ googleClientId: 'cid', emailDelivery: true });
    expect(id).toBe('cid');
  });

  it('falls back to no Google sign-in when the config cannot load', () => {
    const { auth, ctrl } = setup();
    let fallback: string | null | undefined = 'unset';
    auth.config().subscribe((c) => (fallback = c.googleClientId));
    ctrl.expectOne('/api/auth/config').flush('x', { status: 500, statusText: 'err' });
    expect(fallback).toBeNull();
  });

  it('resets the password with the link token and starts a session', () => {
    const { auth, ctrl } = setup();
    auth.resetPassword('tok', 'NeuesPass456').subscribe();
    const req = ctrl.expectOne('/api/auth/reset-password');
    expect(req.request.body).toEqual({ token: 'tok', password: 'NeuesPass456' });
    req.flush(session('r-access'));
    expect(auth.accessToken()).toBe('r-access');
  });

  it('sends the access token when changing the password', () => {
    const { auth, ctrl } = setup();
    auth.login('a@b.tn', 'Passwort123').subscribe();
    ctrl.expectOne('/api/auth/login').flush(session('access-1'));
    auth.changePassword('NeuesPass456', 'Passwort123').subscribe();
    const req = ctrl.expectOne('/api/auth/change-password');
    expect(req.request.headers.get('Authorization')).toBe('Bearer access-1');
    expect(req.request.body).toEqual({ newPassword: 'NeuesPass456', currentPassword: 'Passwort123' });
    req.flush(session('access-2'));
    expect(auth.accessToken()).toBe('access-2');
  });

  it('requests emails without starting a session', () => {
    const { auth, ctrl } = setup();
    auth.forgotPassword('a@b.tn').subscribe();
    auth.requestLoginCode('a@b.tn').subscribe();
    ctrl.expectOne('/api/auth/forgot-password').flush({ success: true });
    ctrl.expectOne('/api/auth/request-login-code').flush({ success: true });
    expect(auth.isAuthenticated()).toBe(false);
  });

  it('logs in, keeps the token in memory only, and sends cookies', () => {
    const { auth, ctrl } = setup();
    let name = '';
    auth.login('a@b.tn', 'Passwort123').subscribe((u) => (name = u.displayName));
    const req = ctrl.expectOne('/api/auth/login');
    expect(req.request.withCredentials).toBe(true);
    expect(req.request.body).toEqual({ email: 'a@b.tn', password: 'Passwort123' });
    req.flush(session());
    expect(name).toBe('Lina');
    expect(auth.accessToken()).toBe('access-1');
    expect(auth.isAuthenticated()).toBe(true);
    expect(JSON.stringify(localStorage)).not.toContain('access-1');
  });

  it('restores the session from the refresh cookie on startup', async () => {
    const { auth, ctrl } = setup();
    const done = auth.ensureRestored();
    ctrl.expectOne('/api/auth/refresh').flush(session('restored'));
    await done;
    expect(auth.status()).toBe('authenticated');
    expect(auth.accessToken()).toBe('restored');
  });

  it('treats 204 (no cookie) and 401 as anonymous', async () => {
    const a = setup();
    const p = a.auth.ensureRestored();
    a.ctrl.expectOne('/api/auth/refresh').flush(null, { status: 204, statusText: 'No Content' });
    await p;
    expect(a.auth.status()).toBe('anonymous');

    let token: string | null = 'x';
    a.auth.refresh().subscribe((t) => (token = t));
    a.ctrl
      .expectOne('/api/auth/refresh')
      .flush({ code: 'INVALID_REFRESH_TOKEN' }, { status: 401, statusText: 'Unauthorized' });
    expect(token).toBeNull();
  });

  it('shares one refresh request between concurrent callers', () => {
    const { auth, ctrl } = setup();
    const tokens: (string | null)[] = [];
    auth.refresh().subscribe((t) => tokens.push(t));
    auth.refresh().subscribe((t) => tokens.push(t));
    ctrl.expectOne('/api/auth/refresh').flush(session('shared'));
    expect(tokens).toEqual(['shared', 'shared']);
  });
});

describe('authInterceptor', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('adds the bearer token to API calls but not to other origins', () => {
    const { auth, http, ctrl } = setup();
    auth.login('a@b.tn', 'x').subscribe();
    ctrl.expectOne('/api/auth/login').flush(session('tok'));

    http.get('/api/student/profile').subscribe();
    expect(ctrl.expectOne('/api/student/profile').request.headers.get('Authorization')).toBe(
      'Bearer tok',
    );
    http.get('https://example.com/data').subscribe();
    expect(ctrl.expectOne('https://example.com/data').request.headers.has('Authorization')).toBe(
      false,
    );
  });

  it('refreshes once on 401 and retries with the new token', () => {
    const { auth, http, ctrl } = setup();
    auth.login('a@b.tn', 'x').subscribe();
    ctrl.expectOne('/api/auth/login').flush(session('old'));

    let body: unknown;
    http.get('/api/student/dashboard').subscribe((b) => (body = b));
    ctrl.expectOne('/api/student/dashboard').flush({}, { status: 401, statusText: 'Unauthorized' });
    ctrl.expectOne('/api/auth/refresh').flush(session('new'));
    const retry = ctrl.expectOne('/api/student/dashboard');
    expect(retry.request.headers.get('Authorization')).toBe('Bearer new');
    retry.flush({ ok: true });
    expect(body).toEqual({ ok: true });
  });

  it('ends the session and redirects to /login when refresh fails', () => {
    const { auth, http, ctrl, router } = setup();
    const nav = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    auth.login('a@b.tn', 'x').subscribe();
    ctrl.expectOne('/api/auth/login').flush(session());

    let failed = false;
    http.get('/api/student/dashboard').subscribe({ error: () => (failed = true) });
    ctrl.expectOne('/api/student/dashboard').flush({}, { status: 401, statusText: 'Unauthorized' });
    ctrl.expectOne('/api/auth/refresh').flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(failed).toBe(true);
    expect(auth.isAuthenticated()).toBe(false);
    expect(nav).toHaveBeenCalledWith(['/login'], expect.anything());
  });

  it('does not try to refresh on 403', () => {
    const { auth, http, ctrl } = setup();
    auth.login('a@b.tn', 'x').subscribe();
    ctrl.expectOne('/api/auth/login').flush(session());
    let status = 0;
    http.get('/api/admin/students').subscribe({ error: (e) => (status = e.status) });
    ctrl.expectOne('/api/admin/students').flush({}, { status: 403, statusText: 'Forbidden' });
    ctrl.expectNone('/api/auth/refresh');
    expect(status).toBe(403);
  });
});

describe('route guards', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('authGuard sends anonymous users to /login with returnUrl', async () => {
    const { ctrl, router } = setup();
    const result = runGuard(authGuard, '/app/path');
    ctrl.expectOne('/api/auth/refresh').flush(null, { status: 204, statusText: 'No Content' });
    expect(router.serializeUrl((await result) as UrlTree)).toBe('/login?returnUrl=%2Fapp%2Fpath');
  });

  it('authGuard lets restored sessions through', async () => {
    const { ctrl } = setup();
    const result = runGuard(authGuard);
    ctrl.expectOne('/api/auth/refresh').flush(session());
    expect(await result).toBe(true);
  });

  it('guestGuard sends signed-in users to the app', async () => {
    const { ctrl, router } = setup();
    const result = runGuard(guestGuard, '/login');
    ctrl.expectOne('/api/auth/refresh').flush(session());
    expect(router.serializeUrl((await result) as UrlTree)).toBe('/app');
  });

  it('onboardedGuard requires finished onboarding', async () => {
    const { ctrl, router } = setup();
    const result = runGuard(onboardedGuard);
    ctrl.expectOne('/api/auth/refresh').flush(session('t', false));
    expect(router.serializeUrl((await result) as UrlTree)).toBe('/welcome');
  });

  it('roleGuard blocks students from staff areas', async () => {
    const { ctrl, router } = setup();
    const result = runGuard(roleGuard('ADMIN', 'TEACHER'), '/admin');
    ctrl.expectOne('/api/auth/refresh').flush(session('t', true, ['STUDENT']));
    expect(router.serializeUrl((await result) as UrlTree)).toBe('/app');
  });
});
