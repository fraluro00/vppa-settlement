import { describe, expect, it } from 'vitest';
import {
  formatMadridDate,
  formatMadridDateTime,
  formatMadridHour,
  formatMadridHourDate,
} from './madrid-date-time';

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

describe('formatMadridHour', () => {
  it('día normal devuelve HH:MM sin paréntesis', () => {
    expect(formatMadridHour('2026-11-20T13:00:00+01:00')).toBe('13:00');
  });

  it('fall-back 25/10: primera hora del día muestra offset', () => {
    expect(formatMadridHour('2026-10-25T00:00:00+02:00')).toBe('00:00 (+02:00)');
  });

  it('fall-back 25/10: primera 02:00 distinguible', () => {
    expect(formatMadridHour('2026-10-25T02:00:00+02:00')).toBe('02:00 (+02:00)');
  });

  it('fall-back 25/10: segunda 02:00 distinguible', () => {
    expect(formatMadridHour('2026-10-25T02:00:00+01:00')).toBe('02:00 (+01:00)');
  });

  it('spring-forward 29/03: 01:00 muestra offset', () => {
    expect(formatMadridHour('2026-03-29T01:00:00+01:00')).toBe('01:00 (+01:00)');
  });

  it('spring-forward 29/03: 03:00 muestra offset +02:00', () => {
    expect(formatMadridHour('2026-03-29T03:00:00+02:00')).toBe('03:00 (+02:00)');
  });

  it('invariancia: mismo instante en Z devuelve el mismo resultado que con offset', () => {
    // 2026-10-25T00:00:00+02:00 = 2026-10-24T22:00:00Z
    expect(formatMadridHour('2026-10-24T22:00:00Z')).toBe('00:00 (+02:00)');
  });

  // Días adyacentes a la transición → sin paréntesis
  it('día anterior al fall-back (2026-10-24) no muestra offset', () => {
    expect(formatMadridHour('2026-10-24T12:00:00+02:00')).toBe('12:00');
  });

  it('día posterior al fall-back (2026-10-26) no muestra offset', () => {
    expect(formatMadridHour('2026-10-26T12:00:00+01:00')).toBe('12:00');
  });

  it('día anterior al spring-forward (2026-03-28) no muestra offset', () => {
    expect(formatMadridHour('2026-03-28T12:00:00+01:00')).toBe('12:00');
  });

  it('día posterior al spring-forward (2026-03-30) no muestra offset', () => {
    expect(formatMadridHour('2026-03-30T12:00:00+02:00')).toBe('12:00');
  });
});

describe('formatMadridDate', () => {
  it('da día y mes en hora de Madrid', () => {
    expect(formatMadridDate('2026-11-20T13:00:00+01:00')).toBe('20/11');
  });

  it('usa el día local de Madrid, no el de UTC', () => {
    expect(formatMadridDate('2026-10-24T22:00:00Z')).toBe('25/10');
  });
});

describe('formatMadridHourDate', () => {
  it('une hora y fecha con un punto medio', () => {
    expect(formatMadridHourDate('2026-11-20T13:00:00+01:00')).toBe('13:00 · 20/11');
  });

  it('conserva el desfase en los días de cambio de hora', () => {
    expect(formatMadridHourDate('2026-10-25T02:00:00+02:00')).toBe('02:00 (+02:00) · 25/10');
  });
});
