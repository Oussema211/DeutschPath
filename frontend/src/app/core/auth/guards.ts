import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import type { Role } from '../api/models';
import { AuthService } from './auth.service';

/** Signed-in users only; otherwise /login?returnUrl=… */
export const authGuard: CanActivateFn = async (_route, state) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  await auth.ensureRestored();
  return auth.isAuthenticated()
    ? true
    : router.createUrlTree(['/login'], { queryParams: { returnUrl: state.url } });
};

/** Login/register pages: already signed-in users go to the app. */
export const guestGuard: CanActivateFn = async () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  await auth.ensureRestored();
  return auth.isAuthenticated() ? router.createUrlTree(['/app']) : true;
};

/** Student area requires a finished onboarding. */
export const onboardedGuard: CanActivateFn = async () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  await auth.ensureRestored();
  return auth.user()?.onboardingCompleted ? true : router.createUrlTree(['/welcome']);
};

/** Onboarding page is only for users who have not finished it. */
export const notOnboardedGuard: CanActivateFn = async () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  await auth.ensureRestored();
  return auth.user()?.onboardingCompleted ? router.createUrlTree(['/app']) : true;
};

/** Role-based access (UI convenience — the API enforces roles independently). */
export function roleGuard(...roles: Role[]): CanActivateFn {
  return async () => {
    const auth = inject(AuthService);
    const router = inject(Router);
    await auth.ensureRestored();
    if (!auth.isAuthenticated()) return router.createUrlTree(['/login']);
    return auth.hasRole(...roles) ? true : router.createUrlTree(['/app']);
  };
}
