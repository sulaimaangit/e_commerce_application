import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { catchError, throwError } from 'rxjs';

export const apiErrorInterceptor: HttpInterceptorFn = (request, next) =>
  next(request).pipe(
    catchError((error: HttpErrorResponse) => {
      const body = error.error as { message?: string; fields?: Record<string, string> } | null;
      return throwError(() => ({
        status: error.status,
        message:
          body?.message ??
          (error.status === 0
            ? 'Unable to reach the server. Check your connection.'
            : 'Something went wrong. Please try again.'),
        fields: body?.fields,
      }));
    }),
  );
