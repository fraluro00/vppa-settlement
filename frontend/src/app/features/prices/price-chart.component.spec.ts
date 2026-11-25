// vi.mock hoisted before imports to intercept uPlot's matchMedia call.
import { vi } from 'vitest';

// jsdom does not implement ResizeObserver.
vi.stubGlobal(
  'ResizeObserver',
  class {
    observe() {}
    disconnect() {}
  },
);

type SeriesData = [number[], number[]];

let lastSetDataArgs: SeriesData | null = null;

vi.mock('uplot', () => ({
  default: class UPlotMock {
    constructor(_opts: unknown, data: SeriesData, _el: HTMLElement) {
      lastSetDataArgs = data;
    }
    setData(data: SeriesData) {
      lastSetDataArgs = data;
    }
    setSize() {}
    destroy() {}
    static tzDate(d: Date) {
      return d;
    }
  },
}));

import { Component, ChangeDetectionStrategy, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { beforeEach, describe, expect, it } from 'vitest';
import { PriceChartComponent } from './price-chart.component';
import { HourlyPrice } from './prices.types';

const PRICES_A: HourlyPrice[] = [
  { hour: '2026-11-20T10:00:00+01:00', priceEurMwh: 50 },
  { hour: '2026-11-20T11:00:00+01:00', priceEurMwh: 80 },
];

const PRICES_B: HourlyPrice[] = [
  { hour: '2026-11-21T10:00:00+01:00', priceEurMwh: 20 },
  { hour: '2026-11-21T11:00:00+01:00', priceEurMwh: 30 },
];

@Component({
  selector: 'test-host',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [PriceChartComponent],
  template: `<app-price-chart [prices]="prices()" />`,
})
class TestHost {
  readonly prices = signal<HourlyPrice[]>(PRICES_A);
}

describe('PriceChartComponent', () => {
  beforeEach(() => {
    lastSetDataArgs = null;
    TestBed.resetTestingModule();
  });

  it('tras cambiar prices, setData recibe los valores de la nueva serie', async () => {
    await TestBed.configureTestingModule({ imports: [TestHost] }).compileComponents();
    const fixture = TestBed.createComponent(TestHost);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    // Cambiar a la segunda serie
    fixture.componentInstance.prices.set(PRICES_B);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    // La última llamada a setData debe tener los valores de PRICES_B
    expect(lastSetDataArgs).not.toBeNull();
    const [, y] = lastSetDataArgs!;
    expect(y).toEqual([20, 30]);
  });
});
