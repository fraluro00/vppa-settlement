import { describe, expect, it } from 'vitest';
import { formatMadridDateTime } from './madrid-date-time';

describe('formatMadridDateTime', () => {
  it('convierte UTC a hora de Madrid en invierno (+01:00)', () => {
    expect(formatMadridDateTime('2026-11-30T19:00:00Z')).toBe('30/11/2026 20:00');
  });

  it('convierte UTC a hora de Madrid en verano (+02:00)', () => {
    expect(formatMadridDateTime('2026-07-01T10:00:00Z')).toBe('01/07/2026 12:00');
  });

  it('respeta el cambio de hora de marzo (la 01:00 UTC ya es 03:00)', () => {
    expect(formatMadridDateTime('2026-03-29T00:30:00Z')).toBe('29/03/2026 01:30');
    expect(formatMadridDateTime('2026-03-29T01:00:00Z')).toBe('29/03/2026 03:00');
  });

  it('cambia de día cuando la hora local pasa de medianoche', () => {
    expect(formatMadridDateTime('2026-12-31T23:30:00Z')).toBe('01/01/2027 00:30');
  });

  it('acepta offsets en la entrada', () => {
    expect(formatMadridDateTime('2026-11-30T20:00:00+01:00')).toBe('30/11/2026 20:00');
  });

  it('devuelve la entrada tal cual si no es una fecha', () => {
    expect(formatMadridDateTime('no-es-fecha')).toBe('no-es-fecha');
  });
});
