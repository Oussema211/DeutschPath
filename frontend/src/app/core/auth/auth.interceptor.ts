import { HttpErrorResponse, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, switchMap, throwError } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthService } from './auth.service';
import { I18nService } from '../i18n/i18n.service';

const AUTH_PATHS = ['/auth/login', '/auth/register', '/auth/refresh', '/auth/logout'];

function isApi(req: HttpRequest<unknown>): boolean {
  return req.url.startsWith(environment.apiBaseUrl);
}

function isAuthCall(req: HttpRequest<unknown>): boolean {
  return AUTH_PATHS.some((p) => req.url.startsWith(environment.apiBaseUrl + p));
}

function withToken(req: HttpRequest<unknown>, token: string | null): HttpRequest<unknown> {
  return token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req;
}

/** Content language: the API returns lessons, exercises and feedback in the student's language. */
function withLang(req: HttpRequest<unknown>, lang: string): HttpRequest<unknown> {
  return req.clone({ setHeaders: { 'X-DP-Lang': lang } });
}

/**
 * Adds the bearer token to API calls. On 401, refreshes once (shared across concurrent requests)
 * and retries; if the refresh fails the session is over and the user is sent to /login.
 */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  if (!isApi(req) || isAuthCall(req)) return next(req);
  const auth = inject(AuthService);
  const router = inject(Router);
  req = withLang(req, inject(I18nService).locale());

  return next(withToken(req, auth.accessToken())).pipe(
    catchError((err: unknown) => {
      // Trial over / subscription lapsed: send the student to the payment page.
      if (err instanceof HttpErrorResponse && err.status === 402 && !router.url.startsWith('/app/subscription')) {
        void router.navigate(['/app/subscription']);
      }
      if (!(err instanceof HttpErrorResponse) || err.status !== 401) return throwError(() => err);
      return auth.refresh().pipe(
        switchMap((token) => {
          if (!token) {
            auth.expire(router.url);
            return throwError(() => err);
          }
          return next(withToken(req, token));
        }),
      );
    }),
  );
};
