import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { ApiError } from '../models/api.models';
import { ToastService } from '../services/toast.service';

export const apiErrorInterceptor: HttpInterceptorFn = (request, next) => {
  const toast = inject(ToastService);
  return next(request).pipe(
    catchError((error: HttpErrorResponse) => {
      const body = isRecord(error.error) ? error.error : {};
      const apiError: ApiError = {
        timestamp: stringValue(body['timestamp']),
        status: numberValue(body['status']) ?? error.status,
        code: stringValue(body['code']),
        message:
          stringValue(body['message']) ??
          (error.status === 0
            ? 'Unable to reach the server. Check your connection.'
            : 'Something went wrong. Please try again.'),
        path: stringValue(body['path']),
        traceId: stringValue(body['traceId']),
        fieldErrors: fieldErrorsValue(body['fieldErrors']),
      };
      if (apiError.status >= 500 && apiError.traceId) toast.showReference(apiError.traceId);
      return throwError(() => apiError);
    }),
  );
};

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function stringValue(value: unknown): string | undefined {
  return typeof value === 'string' ? value : undefined;
}

function numberValue(value: unknown): number | undefined {
  return typeof value === 'number' ? value : undefined;
}

function fieldErrorsValue(value: unknown): ApiError['fieldErrors'] {
  if (!Array.isArray(value)) return [];
  return value.filter(
    (fieldError): fieldError is ApiError['fieldErrors'][number] =>
      isRecord(fieldError) &&
      typeof fieldError['field'] === 'string' &&
      typeof fieldError['message'] === 'string',
  );
}
