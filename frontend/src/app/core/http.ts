import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { SessionStore } from './session';

/** Adds the bearer token to API calls (and only to API calls). */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const token = inject(SessionStore).token();
  if (!token || !request.url.startsWith('/api/')) {
    return next(request);
  }
  return next(request.clone({ setHeaders: { Authorization: `Bearer ${token}` } }));
};

/** A 401 on any call except sign-in means the token is gone: end the session and go to sign-in. */
export const sessionExpiryInterceptor: HttpInterceptorFn = (request, next) => {
  const session = inject(SessionStore);
  const router = inject(Router);
  return next(request).pipe(
    catchError((error: unknown) => {
      if (
        error instanceof HttpErrorResponse &&
        error.status === 401 &&
        !request.url.endsWith('/api/auth/login') &&
        session.signedIn()
      ) {
        session.end();
        router.navigate(['/login'], { queryParams: { reason: 'expired' } });
      }
      return throwError(() => error);
    }),
  );
};

export const signedInGuard: CanActivateFn = (_route, state) => {
  const session = inject(SessionStore);
  return session.signedIn()
    ? true
    : inject(Router).createUrlTree(['/login'], { queryParams: { next: state.url } });
};

/** Route data { roles: ['ADMIN'] } limits a page to those roles. The API enforces the same rule. */
export const roleGuard: CanActivateFn = (route) => {
  const roles = (route.data['roles'] as string[] | undefined) ?? [];
  return roles.length === 0 || inject(SessionStore).hasRole(...roles)
    ? true
    : inject(Router).createUrlTree(['/']);
};
