import { FormControl } from '@angular/forms';
import { describe, expect, it } from 'vitest';
import { decimalsValidator } from './decimal-validators';

const run = (value: unknown, maxDecimals?: number, maxInteger?: number) =>
  decimalsValidator(maxDecimals, maxInteger)(new FormControl(value));

describe('decimalsValidator', () => {
  it('acepta un umbral negativo con decimales (-0,25)', () => {
    expect(run(-0.25)).toBeNull();
  });

  it('acepta el cero', () => {
    expect(run(0)).toBeNull();
  });

  it('acepta positivos con 1 y 2 decimales', () => {
    expect(run(150.5)).toBeNull();
    expect(run(150.55)).toBeNull();
  });

  it('acepta el máximo de 8 dígitos enteros, también en negativo', () => {
    expect(run(12345678.99)).toBeNull();
    expect(run(-12345678.99)).toBeNull();
  });

  it('rechaza 9 dígitos enteros (123456789)', () => {
    expect(run(123456789)).toEqual({ decimals: { reason: 'tooManyIntegerDigits' } });
    expect(run(-123456789)).toEqual({ decimals: { reason: 'tooManyIntegerDigits' } });
  });

  it('rechaza más de 2 decimales', () => {
    expect(run(0.123)).toEqual({ decimals: { reason: 'tooManyDecimals' } });
    expect(run(-55.555)).toEqual({ decimals: { reason: 'tooManyDecimals' } });
  });

  it('rechaza notación exponencial y valores no numéricos', () => {
    expect(run(1e21)).toEqual({ decimals: { reason: 'notANumber' } });
    expect(run('abc')).toEqual({ decimals: { reason: 'notANumber' } });
    expect(run(NaN)).toEqual({ decimals: { reason: 'notANumber' } });
  });

  it('deja pasar vacío y null (lo gestiona required)', () => {
    expect(run(null)).toBeNull();
    expect(run('')).toBeNull();
    expect(run(undefined)).toBeNull();
  });

  it('respeta los límites configurados', () => {
    expect(run(1.5, 1, 3)).toBeNull();
    expect(run(1.55, 1, 3)).not.toBeNull();
    expect(run(1000, 1, 3)).not.toBeNull();
  });
});
