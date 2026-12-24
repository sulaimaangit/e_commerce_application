import { FormControl } from '@angular/forms';
import { passwordValidators } from './password.validator';

describe('passwordValidators', () => {
  const valid = (value: string) => new FormControl(value, passwordValidators()).valid;

  it('accepts 8 to 72 characters with a letter and a number', () => {
    for (const ok of ['StrongPass123', 'pass word 1', 'पासवर्डपासवर्ड1', `a1${'x'.repeat(70)}`]) expect(valid(ok)).toBe(true);
  });

  it('refuses short, overlong, letters-only and digits-only passwords', () => {
    for (const bad of ['', 'Short1', `a1${'x'.repeat(71)}`, 'alllettersonly', '123456789012']) expect(valid(bad)).toBe(false);
  });
});
