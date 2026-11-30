import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

/**
 * Número con como máximo `maxDecimals` decimales y `maxInteger` dígitos enteros (@Digits del backend).
 * Admite cero y negativos; la obligatoriedad la decide Validators.required.
 */
export function decimalsValidator(maxDecimals = 2, maxInteger = 8): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const raw = String(control.value ?? '').trim();
    if (!raw || raw === 'null' || raw === 'undefined') return null;
    if (!Number.isFinite(Number(raw)) || /e/i.test(raw)) {
      return { decimals: { reason: 'notANumber' } };
    }
    const [intPart, decPart = ''] = raw.replace(/^[-+]/, '').split('.');
    if (intPart.length > maxInteger) return { decimals: { reason: 'tooManyIntegerDigits' } };
    if (decPart.length > maxDecimals) return { decimals: { reason: 'tooManyDecimals' } };
    return null;
  };
}
