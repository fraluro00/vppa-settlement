import { describe, expect, it } from 'vitest';
import { EurMwhPipe } from './eur-mwh.pipe';

describe('EurMwhPipe', () => {
  const pipe = new EurMwhPipe();

  it('formatea con 2 decimales y unidad', () => {
    expect(pipe.transform(169.48)).toBe('169,48 €/MWh');
  });

  it('agrupa miles también en 4 cifras', () => {
    expect(pipe.transform(1234.5)).toBe('1.234,50 €/MWh');
  });

  it('devuelve "—" para null', () => {
    expect(pipe.transform(null)).toBe('—');
  });

  it('omite la unidad cuando showUnit = false', () => {
    expect(pipe.transform(1234.5, false)).toBe('1.234,50');
  });
});
