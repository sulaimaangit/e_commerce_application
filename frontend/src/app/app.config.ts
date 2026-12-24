import { DATE_PIPE_DEFAULT_OPTIONS, registerLocaleData } from '@angular/common';
import localeEnIn from '@angular/common/locales/en-IN';
import {
  ApplicationConfig,
  DEFAULT_CURRENCY_CODE,
  LOCALE_ID,
  inject,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
  provideZonelessChangeDetection,
} from '@angular/core';
import { TitleStrategy, provideRouter, withPreloading } from '@angular/router';
import { SelectivePreloading } from './core/selective-preloading';
import { SeoTitleStrategy } from './core/services/seo.service';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { catchError, of, tap } from 'rxjs';
import { routes } from './app.routes';
import { authTokenInterceptor } from './core/interceptors/auth-token.interceptor';
import { apiErrorInterceptor } from './core/interceptors/error-handler.interceptor';
import { getCacheInterceptor } from './core/interceptors/get-cache.interceptor';
import { AuthService } from './features/auth/auth.service';
import { AuthState } from './core/services/auth-state.service';
import { ToastService } from './core/services/toast.service';

registerLocaleData(localeEnIn);

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideZonelessChangeDetection(),
    provideRouter(routes, withPreloading(SelectivePreloading)),
    { provide: TitleStrategy, useClass: SeoTitleStrategy },
    provideAppInitializer(() => {
      const authService = inject(AuthService);
      const authState = inject(AuthState);
      const toast = inject(ToastService);
      // Nobody has signed in from this browser: skip the refresh call that would only answer 401.
      if (!authState.hasSessionHint()) return of(null);
      return authService.refresh().pipe(
        tap((result) => authState.setSession(result)),
        catchError((error: unknown) => {
          const status = errorStatus(error);
          // The session behind the hint has expired or was revoked: forget it so later visits skip the call.
          if (status === 401) authState.clear();
          if (status !== 401) {
            const message = errorMessage(error) ?? 'Unable to restore your session.';
            const traceId = errorTraceId(error);
            if (status !== undefined && status >= 500 && traceId) {
              toast.showWithReference(message, traceId);
            } else {
              toast.show(message);
            }
          }
          return of(null);
        }),
      );
    }),
    { provide: LOCALE_ID, useValue: 'en-IN' },
    { provide: DEFAULT_CURRENCY_CODE, useValue: 'INR' },
    { provide: DATE_PIPE_DEFAULT_OPTIONS, useValue: { timezone: '+0530' } },
    provideHttpClient(
      withInterceptors([authTokenInterceptor, getCacheInterceptor, apiErrorInterceptor]),
    ),
  ],
};

function errorStatus(error: unknown): number | undefined {
  if (typeof error !== 'object' || error === null || !('status' in error)) return undefined;
  const status = (error as { status?: unknown }).status;
  return typeof status === 'number' ? status : undefined;
}

function errorMessage(error: unknown): string | undefined {
  if (typeof error !== 'object' || error === null || !('message' in error)) return undefined;
  const message = (error as { message?: unknown }).message;
  return typeof message === 'string' ? message : undefined;
}

function errorTraceId(error: unknown): string | undefined {
  if (typeof error !== 'object' || error === null || !('traceId' in error)) return undefined;
  const traceId = (error as { traceId?: unknown }).traceId;
  return typeof traceId === 'string' ? traceId : undefined;
}
