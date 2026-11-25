import { describe, expect, it } from 'vitest';
import { computeSummary, formatMadridHour, toChartData } from './price-math';
import { HourlyPrice } from './prices.types';

function price(hour: string, value: number): HourlyPrice {
  return { hour, priceEurMwh: value };
}

describe('computeSummary', () => {
  it('devuelve null con lista vacía', () => {
    expect(computeSummary([])).toBeNull();
  });

  it('calcula media, máximo y mínimo correctamente', () => {
    const prices = [
      price('2026-11-20T10:00:00+01:00', 50),
      price('2026-11-20T11:00:00+01:00', 100),
      price('2026-11-20T12:00:00+01:00', 30),
    ];
    const s = computeSummary(prices)!;
    expect(s.avg).toBeCloseTo(60);
    expect(s.max.value).toBe(100);
    expect(s.max.hour).toBe('2026-11-20T11:00:00+01:00');
    expect(s.min.value).toBe(30);
    expect(s.min.hour).toBe('2026-11-20T12:00:00+01:00');
  });

  it('en caso de empate devuelve el primero (determinista)', () => {
    const prices = [
      price('2026-11-20T10:00:00+01:00', 100),
      price('2026-11-20T11:00:00+01:00', 100),
    ];
    const s = computeSummary(prices)!;
    expect(s.max.hour).toBe('2026-11-20T10:00:00+01:00');
  });

  it('un precio negativo participa igual', () => {
    const prices = [
      price('2026-11-20T10:00:00+01:00', -10),
      price('2026-11-20T11:00:00+01:00', 50),
    ];
    const s = computeSummary(prices)!;
    expect(s.min.value).toBe(-10);
    expect(s.avg).toBeCloseTo(20);
  });
});

describe('toChartData', () => {
  it('un día normal produce 24 puntos con timestamps consecutivos cada 3600 s', () => {
    const prices = Array.from({ length: 24 }, (_, i) => {
      const hh = String(i).padStart(2, '0');
      return price(`2026-11-20T${hh}:00:00+01:00`, i * 10);
    });
    const { x, y } = toChartData(prices);
    expect(x).toHaveLength(24);
    expect(y).toHaveLength(24);
    for (let i = 1; i < 24; i++) {
      expect(x[i] - x[i - 1]).toBe(3600);
    }
  });

  it('entrada desordenada → x estrictamente creciente', () => {
    // Tres horas consecutivas llegadas en orden inverso (backend sin ORDER BY)
    const prices = [
      price('2026-11-20T02:00:00+01:00', 30),
      price('2026-11-20T00:00:00+01:00', 10),
      price('2026-11-20T01:00:00+01:00', 20),
    ];
    const { x, y } = toChartData(prices);
    // Sin huecos (horas consecutivas) → 3 puntos, x creciente, y reordenado
    expect(x).toHaveLength(3);
    expect(x[0]).toBeLessThan(x[1]);
    expect(x[1]).toBeLessThan(x[2]);
    expect(y).toEqual([10, 20, 30]);
  });

  it('un día que falta entre dos rangos inserta un punto null de corte', () => {
    // Día 20 (3 horas) + salto de 2 días + día 23 (3 horas)
    const day20 = Array.from({ length: 3 }, (_, i) =>
      price(`2026-11-20T${String(i).padStart(2, '0')}:00:00+01:00`, 50),
    );
    const day23 = Array.from({ length: 3 }, (_, i) =>
      price(`2026-11-23T${String(i).padStart(2, '0')}:00:00+01:00`, 60),
    );
    const { x, y } = toChartData([...day20, ...day23]);

    // Debe haber exactamente un punto null que separa los dos rangos
    expect(y.filter((v) => v === null)).toHaveLength(1);
    // El null aparece después del último punto del día 20 y antes del primero del 23
    const nullIdx = y.indexOf(null);
    expect(nullIdx).toBeGreaterThan(2);
    expect(nullIdx).toBeLessThan(x.length - 3);
    // x sigue siendo estrictamente creciente (incluyendo el punto sintético)
    for (let i = 1; i < x.length; i++) {
      expect(x[i]).toBeGreaterThan(x[i - 1]);
    }
  });

  it('fall-back 2026-10-25 produce 25 puntos con epoch estrictamente creciente', () => {
    // El 25/10 hay dos 02:00: una con +02:00 (antes del cambio) y otra con +01:00 (después).
    const hours = [
      '2026-10-25T00:00:00+02:00',
      '2026-10-25T01:00:00+02:00',
      '2026-10-25T02:00:00+02:00', // primera 02:00 (aún verano)
      '2026-10-25T02:00:00+01:00', // segunda 02:00 (ya invierno)
      '2026-10-25T03:00:00+01:00',
      ...Array.from({ length: 20 }, (_, i) => {
        const hh = String(i + 4).padStart(2, '0');
        return `2026-10-25T${hh}:00:00+01:00`;
      }),
    ];
    const prices = hours.map((h) => price(h, 50));
    const { x } = toChartData(prices);
    expect(x).toHaveLength(25);
    for (let i = 1; i < x.length; i++) {
      expect(x[i]).toBeGreaterThan(x[i - 1]);
    }
  });

  it('spring-forward 2026-03-29 produce 23 puntos con epoch estrictamente creciente', () => {
    // El 29/03 no hay 02:00: salta de 01:00+01:00 a 03:00+02:00.
    const hours = [
      '2026-03-29T00:00:00+01:00',
      '2026-03-29T01:00:00+01:00',
      // 02:00 no existe
      '2026-03-29T03:00:00+02:00',
      ...Array.from({ length: 20 }, (_, i) => {
        const hh = String(i + 4).padStart(2, '0');
        return `2026-03-29T${hh}:00:00+02:00`;
      }),
    ];
    const prices = hours.map((h) => price(h, 50));
    const { x } = toChartData(prices);
    expect(x).toHaveLength(23);
    for (let i = 1; i < x.length; i++) {
      expect(x[i]).toBeGreaterThan(x[i - 1]);
    }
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
