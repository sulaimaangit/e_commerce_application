import { FormControl } from '@angular/forms';
import { emailErrorMessage, emailValidator, isWellFormedEmail, normaliseEmail } from './email.validator';

describe('email validator', () => {
  const check = (value: string) => emailValidator()(new FormControl(value));

  it('trims and lower-cases', () => {
    expect(normaliseEmail('  Asha.Rao@Example.COM ')).toBe('asha.rao@example.com');
    expect(normaliseEmail(null)).toBe('');
    expect(normaliseEmail(undefined)).toBe('');
  });

  it('accepts ordinary addresses, including padding, upper case, plus tags and subdomains', () => {
    for (const ok of ['a@b.co', '  Name@Example.COM  ', 'first.last@example.com', 'name+tag@example.co.in', "o'brien@example.ie", 'x@mail.sub.example.org']) {
      expect(check(ok)).toBeNull();
      expect(isWellFormedEmail(ok)).toBe(true);
    }
  });

  it('rejects malformed addresses', () => {
    for (const bad of ['plain', '@example.com', 'a@', 'a@@b.com', 'a b@example.com', 'a@b', 'a@b.c', 'a..b@example.com', '.a@example.com', 'a.@example.com', 'a@-x.com', 'a@exam_ple.com', 'a@example..com']) {
      expect(check(bad)).toEqual({ emailFormat: true });
      expect(isWellFormedEmail(bad)).toBe(false);
    }
  });

  it('leaves an empty value to the required validator', () => {
    expect(check('')).toBeNull();
    expect(check('   ')).toBeNull();
  });

  it('rejects anything over 254 characters with its own error', () => {
    const tooLong = `${'a'.repeat(250)}@example.com`;
    expect(check(tooLong)).toEqual({ emailTooLong: true });
    expect(isWellFormedEmail(tooLong)).toBe(false);
  });

  it('explains each failure, and a server message wins', () => {
    const control = new FormControl('');
    control.setErrors({ required: true });
    expect(emailErrorMessage(control)).toBe('Enter your email address.');
    control.setErrors({ emailTooLong: true });
    expect(emailErrorMessage(control)).toContain('254');
    control.setErrors({ emailFormat: true });
    expect(emailErrorMessage(control)).toContain('valid email address');
    control.setErrors({ server: 'Please use a permanent email address. Disposable email services aren\'t accepted' });
    expect(emailErrorMessage(control)).toContain('permanent email address');
    expect(emailErrorMessage(null)).toContain('valid email address');
  });
});
