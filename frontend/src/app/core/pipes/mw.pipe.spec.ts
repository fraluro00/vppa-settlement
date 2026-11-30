import { describe, expect, it } from 'vitest';
import { MwPipe } from './mw.pipe';

describe('MwPipe', () => {
  const pipe = new MwPipe();

  it('formatea un número con 2 decimales y unidad', () => {
    expect(pipe.transform(169.48)).toBe('169,48 MW');
  });

  it('agrupa miles también en 4 cifras', () => {
    expect(pipe.transform(1234.5)).toBe('1.234,50 MW');
  });

  it('devuelve "—" para null', () => {
    expect(pipe.transform(null)).toBe('—');
  });

  it('devuelve "—" para undefined', () => {
    expect(pipe.transform(undefined)).toBe('—');
  });

  it('omite la unidad cuando showUnit = false', () => {
    expect(pipe.transform(10, false)).toBe('10,00');
  });

  it('formatea valores negativos manteniendo el signo', () => {
    expect(pipe.transform(-5.5)).toBe('-5,50 MW');
  });
});
