import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, switchMap, tap, throwError } from 'rxjs';
import { AuthService } from '../../features/auth/auth.service';
import { AuthState } from '../services/auth-state.service';

export const authTokenInterceptor: HttpInterceptorFn = (request, next) => {
  const authState = inject(AuthState);
  const token = authState.token();
  const path = request.url.split('?')[0];
  if (!token || !request.url.startsWith('/api/') || [
    '/api/auth/login',
    '/api/auth/register',
    '/api/auth/google',
    '/api/auth/config',
    '/api/auth/refresh',
    '/api/auth/logout',
    // opened from emails, with or without a session; a stale bearer token must not turn them into a 401
    '/api/auth/verify-email',
    '/api/auth/forgot-password',
    '/api/auth/reset-password',
    '/api/auth/confirm-email-change',
  ].includes(path)) {
    return next(request);
  }

  const authService = inject(AuthService);
  const authenticatedRequest = request.clone({ setHeaders: { Authorization: `Bearer ${token}` } });
  return next(authenticatedRequest).pipe(
    catchError((error: unknown) => {
      if (errorStatus(error) !== 401) return throwError(() => error);
      return authService.refresh().pipe(
        tap((result) => authState.setSession(result)),
        switchMap((result) => next(request.clone({
          setHeaders: { Authorization: `Bearer ${result.token}` },
        }))),
        catchError((refreshError: unknown) => {
          if (errorStatus(refreshError) === 401) authState.clear();
          return throwError(() => refreshError);
        }),
      );
    }),
  );
};

function errorStatus(error: unknown): number | undefined {
  if (typeof error !== 'object' || error === null || !('status' in error)) return undefined;
  const status = (error as { status?: unknown }).status;
  return typeof status === 'number' ? status : undefined;
}
