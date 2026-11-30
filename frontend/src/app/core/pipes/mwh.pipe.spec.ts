import { describe, expect, it } from 'vitest';
import { MwhPipe } from './mwh.pipe';

describe('MwhPipe', () => {
  const pipe = new MwhPipe();

  it('formatea con 2 decimales y unidad', () => {
    expect(pipe.transform(1234.5)).toBe('1.234,50 MWh');
  });

  it('devuelve "—" para null', () => {
    expect(pipe.transform(null)).toBe('—');
  });

  it('omite la unidad cuando showUnit = false', () => {
    expect(pipe.transform(10, false)).toBe('10,00');
  });
});
