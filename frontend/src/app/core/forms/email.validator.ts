import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

/** RFC 5321 limit for a whole address. */
export const EMAIL_MAX_LENGTH = 254;

// Mirrors the server's EmailPolicy: dot-separated "atext" local part, dotted domain labels, a 2+ letter last label.
const EMAIL_SHAPE =
  /^[a-z0-9!#$%&'*+/=?^_`{|}~-]+(\.[a-z0-9!#$%&'*+/=?^_`{|}~-]+)*@([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}$/;

/** What is sent to the server: trimmed and lower-cased, so "  Asha@Example.COM " and "asha@example.com" are one address. */
export function normaliseEmail(value: string | null | undefined): string {
  return (value ?? '').trim().toLowerCase();
}

export function isWellFormedEmail(value: string): boolean {
  const email = normaliseEmail(value);
  return email.length > 0 && email.length <= EMAIL_MAX_LENGTH && EMAIL_SHAPE.test(email);
}

/**
 * Validates the trimmed, lower-cased value. An empty value is left to {@code Validators.required}. Errors:
 * {@code emailTooLong} and {@code emailFormat}.
 */
export function emailValidator(): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const email = normaliseEmail(control.value as string | null);
    if (!email) return null;
    if (email.length > EMAIL_MAX_LENGTH) return { emailTooLong: true };
    return EMAIL_SHAPE.test(email) ? null : { emailFormat: true };
  };
}

/** A human message for a failing email control (a server message wins, then the specific local one). */
export function emailErrorMessage(control: AbstractControl | null): string {
  const server = control?.getError('server');
  if (typeof server === 'string') return server;
  if (control?.hasError('required')) return 'Enter your email address.';
  if (control?.hasError('emailTooLong')) return `Email address must be at most ${EMAIL_MAX_LENGTH} characters.`;
  return 'Enter a valid email address, like name@example.com.';
}
