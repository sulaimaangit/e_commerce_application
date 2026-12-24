import { ValidatorFn, Validators } from '@angular/forms';

/** Shown under every field that takes a new password. Same wording as the server's PasswordPolicy. */
export const PASSWORD_POLICY = 'Use 8 to 72 characters with at least one letter and one number.';

/** For new passwords (never for signing in). The server checks again, and also refuses very common passwords. */
export function passwordValidators(): ValidatorFn[] {
  return [
    Validators.required,
    Validators.minLength(8),
    Validators.maxLength(72),
    Validators.pattern(/^(?=.*\p{L})(?=.*\d).+$/u),
  ];
}
