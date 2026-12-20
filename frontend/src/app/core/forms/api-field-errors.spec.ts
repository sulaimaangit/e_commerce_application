import { FormControl, FormGroup } from '@angular/forms';
import { describe, expect, it } from 'vitest';
import {
  applyApiFieldErrors,
  clearApiFieldErrors,
  serverFieldError,
} from './api-field-errors';

describe('API field errors', () => {
  it('maps known fields to controls and leaves unknown fields for the form message', () => {
    const form = new FormGroup({ email: new FormControl('') });
    const error = {
      status: 400,
      message: 'Validation failed',
      fieldErrors: [{ field: 'email', message: 'Email is already registered' }],
    };

    expect(applyApiFieldErrors(form, error)).toBe(true);
    expect(serverFieldError(form.controls.email, 'Enter an email')).toBe(
      'Email is already registered',
    );
    expect(applyApiFieldErrors(form, { ...error, fieldErrors: [{ field: 'unknown', message: 'bad' }] }))
      .toBe(false);
  });

  it('clears server errors without removing local validators', () => {
    const form = new FormGroup({
      email: new FormControl('', { validators: (control) => (control.value ? null : { required: true }) }),
    });
    applyApiFieldErrors(form, {
      status: 400,
      message: 'Validation failed',
      fieldErrors: [{ field: 'email', message: 'Email is already registered' }],
    });

    clearApiFieldErrors(form);

    expect(form.controls.email.hasError('server')).toBe(false);
    expect(form.controls.email.hasError('required')).toBe(true);
  });
});
