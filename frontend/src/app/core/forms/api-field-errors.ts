import { AbstractControl, FormGroup } from '@angular/forms';
import { ApiError } from '../models/api.models';

export function applyApiFieldErrors(form: FormGroup, error: unknown): boolean {
  if (!isApiError(error) || error.fieldErrors.length === 0) return false;

  let mappedCount = 0;
  for (const fieldError of error.fieldErrors) {
    const control = form.get(fieldError.field);
    if (!control) continue;
    control.setErrors({ ...control.errors, server: fieldError.message });
    control.markAsTouched();
    mappedCount += 1;
  }
  return mappedCount === error.fieldErrors.length;
}

export function clearApiFieldErrors(form: FormGroup): void {
  for (const control of Object.values(form.controls)) {
    if (!control.hasError('server')) continue;
    const errors = { ...control.errors };
    delete errors['server'];
    control.setErrors(Object.keys(errors).length ? errors : null);
  }
}

export function serverFieldError(control: AbstractControl | null, fallback: string): string {
  const error = control?.getError('server');
  return typeof error === 'string' ? error : fallback;
}

export function apiErrorMessage(error: unknown, fallback: string): string {
  if (typeof error !== 'object' || error === null || !('message' in error)) return fallback;
  const message = (error as { message?: unknown }).message;
  return typeof message === 'string' ? message : fallback;
}

function isApiError(error: unknown): error is ApiError {
  return (
    typeof error === 'object' &&
    error !== null &&
    'fieldErrors' in error &&
    Array.isArray(error.fieldErrors) &&
    error.fieldErrors.every(
      (fieldError) =>
        typeof fieldError === 'object' &&
        fieldError !== null &&
        'field' in fieldError &&
        typeof fieldError.field === 'string' &&
        'message' in fieldError &&
        typeof fieldError.message === 'string',
    )
  );
}
