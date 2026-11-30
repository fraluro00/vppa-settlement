import { describe, expect, it } from 'vitest';
import { formatDecimal } from './decimal';

describe('formatDecimal', () => {
  it('agrupa miles también en 4 cifras', () => {
    expect(formatDecimal(1234.5)).toBe('1.234,50');
  });

  it('agrupa miles en 5 cifras o más', () => {
    expect(formatDecimal(12345.678)).toBe('12.345,68');
    expect(formatDecimal(999_999_999.99)).toBe('999.999.999,99');
  });

  it('no agrupa por debajo de 1000', () => {
    expect(formatDecimal(169.48)).toBe('169,48');
  });

  it('signed añade + a positivos y mantiene - en negativos', () => {
    expect(formatDecimal(1234.5, true)).toBe('+1.234,50');
    expect(formatDecimal(-1234.5, true)).toBe('-1.234,50');
  });

  it('signed no pone signo al cero', () => {
    expect(formatDecimal(0, true)).toBe('0,00');
  });
});
