import { describe, expect, it } from 'vitest';
import { EurPipe } from './eur.pipe';

describe('EurPipe', () => {
  const pipe = new EurPipe();

  it('formatea con separador de miles, 2 decimales y €', () => {
    expect(pipe.transform(1234.5)).toBe('1.234,50 €');
  });

  it('devuelve "—" para null y undefined', () => {
    expect(pipe.transform(null)).toBe('—');
    expect(pipe.transform(undefined)).toBe('—');
  });

  it('signed: añade + a los positivos', () => {
    expect(pipe.transform(1234.5, true)).toBe('+1.234,50 €');
  });

  it('signed: mantiene - en los negativos', () => {
    expect(pipe.transform(-1234.5, true)).toBe('-1.234,50 €');
  });

  it('signed: el cero no lleva signo', () => {
    expect(pipe.transform(0, true)).toBe('0,00 €');
  });

  it('soporta el máximo de NUMERIC(14,2) con signo', () => {
    expect(pipe.transform(999_999_999_999.99, true)).toBe('+999.999.999.999,99 €');
    expect(pipe.transform(-999_999_999_999.99, true)).toBe('-999.999.999.999,99 €');
  });

  it('un valor negativo que redondea a cero no lleva signo', () => {
    expect(pipe.transform(-0.004, true)).toBe('0,00 €');
  });
});
