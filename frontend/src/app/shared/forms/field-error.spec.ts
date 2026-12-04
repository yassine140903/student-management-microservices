import { FormControl, Validators } from '@angular/forms';
import { fieldError } from './field-error';
import { emptyToNull, integer, notBlank } from './validators';

const errorOf = (value: unknown, ...validators: Parameters<typeof Validators.compose>[0]) =>
  fieldError(new FormControl(value, Validators.compose(validators)));

describe('fieldError', () => {
  it('gives one readable message per validation error', () => {
    expect(errorOf('ok', Validators.required)).toBe('');
    expect(errorOf('', Validators.required)).toBe('This field is required');
    expect(errorOf('  ', notBlank)).toBe('This field is required');
    expect(errorOf(0, Validators.min(1))).toBe('Must be at least 1');
    expect(errorOf(21, Validators.max(20))).toBe('Must be at most 20');
    expect(errorOf('abcd', Validators.maxLength(3))).toBe('At most 3 characters');
    expect(errorOf('a1', Validators.pattern(/^[a-z]+$/))).toBe('Invalid format');
    expect(errorOf('x', Validators.email)).toBe('Enter a valid email address');
    expect(errorOf(1.5, integer)).toBe('Must be a whole number');
    expect(fieldError(new FormControl('', () => ({ matDatepickerParse: true })))).toBe(
      'Enter a valid date',
    );
    expect(fieldError(new FormControl('', () => ({ other: true })))).toBe('Invalid value');
  });

  it('sends blank optional text as null', () => {
    expect(emptyToNull('  ')).toBeNull();
    expect(emptyToNull(' Tunis ')).toBe('Tunis');
    expect(errorOf(2, integer)).toBe('');
  });
});
