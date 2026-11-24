// vi.mock is hoisted before imports, so uPlot's matchMedia call is intercepted.
import { vi } from 'vitest';
vi.mock('uplot', () => ({
  default: class UPlotMock {
    constructor() {}
    setData() {}
    setSize() {}
    destroy() {}
    static tzDate(d: Date) {
      return d;
    }
  },
}));

import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { beforeEach, describe, expect, it } from 'vitest';
import { of } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { PricesService } from './prices.service';
import { PriceChartComponent } from './price-chart.component';
import { PricesPage } from './prices.page';
import { HourlyPrice } from './prices.types';

// Stub del componente de gráfica para no instanciar uPlot en tests
@Component({
  selector: 'app-price-chart',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<div data-testid="price-chart-stub"></div>`,
})
class PriceChartStub {
  readonly prices = input.required<HourlyPrice[]>();
}

function makeAuth(isAdmin: boolean) {
  return {
    isAdmin: signal(isAdmin),
    isAuthenticated: signal(true),
    username: signal('user'),
    role: signal(isAdmin ? 'ADMIN' : 'VIEWER'),
    logout: () => {},
  } as unknown as AuthService;
}

const SAMPLE_PRICES: HourlyPrice[] = [
  { hour: '2026-11-20T10:00:00+01:00', priceEurMwh: 50 },
  { hour: '2026-11-20T11:00:00+01:00', priceEurMwh: 100 },
  { hour: '2026-11-20T12:00:00+01:00', priceEurMwh: 30 },
];

async function setup(opts: { isAdmin?: boolean; prices?: HourlyPrice[] | null } = {}) {
  const { isAdmin = false, prices = SAMPLE_PRICES } = opts;

  const priceSvc = {
    getPrices: () => (prices === null ? of([]) : of(prices ?? SAMPLE_PRICES)),
    ingest: () => of({ date: '2026-11-20', hours: 24 }),
  } as unknown as PricesService;

  TestBed.resetTestingModule();
  await TestBed.configureTestingModule({
    imports: [PricesPage],
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      { provide: AuthService, useValue: makeAuth(isAdmin) },
      { provide: PricesService, useValue: priceSvc },
    ],
  })
    .overrideComponent(PricesPage, {
      remove: { imports: [PriceChartComponent] },
      add: { imports: [PriceChartStub] },
    })
    .compileComponents();

  const fixture = TestBed.createComponent(PricesPage);
  fixture.detectChanges();
  await fixture.whenStable();
  fixture.detectChanges();

  const el = fixture.nativeElement as HTMLElement;
  return { fixture, el };
}

describe('PricesPage', () => {
  beforeEach(() => TestBed.resetTestingModule());

  describe('botón ingestar', () => {
    it('no se renderiza para VIEWER', async () => {
      const { el } = await setup({ isAdmin: false });
      expect(el.querySelector('[data-testid="btn-ingestar"]')).toBeNull();
    });

    it('se renderiza para ADMIN', async () => {
      const { el } = await setup({ isAdmin: true });
      expect(el.querySelector('[data-testid="btn-ingestar"]')).not.toBeNull();
    });
  });

  describe('validación del formulario', () => {
    async function getForm(el: HTMLElement) {
      return {
        from: el.querySelector('[data-testid="input-from"]') as HTMLInputElement,
        to: el.querySelector('[data-testid="input-to"]') as HTMLInputElement,
        btn: el.querySelector('[data-testid="btn-consultar"]') as HTMLButtonElement,
      };
    }

    async function setRange(
      fixture: ReturnType<typeof TestBed.createComponent<PricesPage>>,
      el: HTMLElement,
      from: string,
      to: string,
    ) {
      const { from: fEl, to: tEl } = await getForm(el);
      fEl.value = from;
      fEl.dispatchEvent(new Event('input'));
      tEl.value = to;
      tEl.dispatchEvent(new Event('input'));
      fixture.detectChanges();
    }

    it('1 día (from = to) es válido', async () => {
      const { fixture, el } = await setup();
      await setRange(fixture, el, '2026-11-20', '2026-11-20');
      expect(el.querySelector('[data-testid="range-error"]')).toBeNull();
      const btn = el.querySelector('[data-testid="btn-consultar"]') as HTMLButtonElement;
      expect(btn.disabled).toBe(false);
    });

    it('31 días inclusivos (diff = 30) es válido', async () => {
      const { fixture, el } = await setup();
      await setRange(fixture, el, '2026-11-01', '2026-12-01');
      expect(el.querySelector('[data-testid="range-error"]')).toBeNull();
      const btn = el.querySelector('[data-testid="btn-consultar"]') as HTMLButtonElement;
      expect(btn.disabled).toBe(false);
    });

    it('32 días (diff = 31) es inválido y muestra mensaje', async () => {
      const { fixture, el } = await setup();
      await setRange(fixture, el, '2026-11-01', '2026-12-02');
      expect(el.querySelector('[data-testid="range-error"]')).not.toBeNull();
      const btn = el.querySelector('[data-testid="btn-consultar"]') as HTMLButtonElement;
      expect(btn.disabled).toBe(true);
    });

    it('to < from es inválido', async () => {
      const { fixture, el } = await setup();
      await setRange(fixture, el, '2026-11-20', '2026-11-01');
      expect(el.querySelector('[data-testid="range-error"]')).not.toBeNull();
      const btn = el.querySelector('[data-testid="btn-consultar"]') as HTMLButtonElement;
      expect(btn.disabled).toBe(true);
    });
  });

  describe('estados', () => {
    it('muestra estado vacío cuando no hay precios', async () => {
      const { el } = await setup({ prices: [] });
      expect(el.querySelector('[data-testid="state-empty"]')).not.toBeNull();
    });

    it('muestra las tres métricas con datos', async () => {
      const { el } = await setup({ prices: SAMPLE_PRICES });
      expect(el.querySelector('[data-testid="price-avg"]')).not.toBeNull();
      expect(el.querySelector('[data-testid="price-max"]')).not.toBeNull();
      expect(el.querySelector('[data-testid="price-min"]')).not.toBeNull();
    });
  });

  describe('toggle gráfica / tabla', () => {
    it('clic en btn-ver-tabla muestra la tabla y oculta el chart', async () => {
      const { fixture, el } = await setup({ prices: SAMPLE_PRICES });
      expect(el.querySelector('[data-testid="price-chart-stub"]')).not.toBeNull();
      expect(el.querySelector('[data-testid="price-table"]')).toBeNull();

      const btn = el.querySelector('[data-testid="btn-ver-tabla"]') as HTMLButtonElement;
      btn.click();
      fixture.detectChanges();
      await fixture.whenStable();
      fixture.detectChanges();

      expect(el.querySelector('[data-testid="price-chart-stub"]')).toBeNull();
      const table = el.querySelector('[data-testid="price-table"]');
      expect(table).not.toBeNull();
      // Una fila por precio
      expect(table!.querySelectorAll('tbody tr')).toHaveLength(SAMPLE_PRICES.length);
    });

    it('la tabla del 25/10 muestra las dos 02:00 con offsets distintos', async () => {
      const dstPrices: HourlyPrice[] = [
        { hour: '2026-10-25T02:00:00+02:00', priceEurMwh: 50 },
        { hour: '2026-10-25T02:00:00+01:00', priceEurMwh: 60 },
      ];
      const { fixture, el } = await setup({ prices: dstPrices });

      const btn = el.querySelector('[data-testid="btn-ver-tabla"]') as HTMLButtonElement;
      btn.click();
      fixture.detectChanges();
      await fixture.whenStable();
      fixture.detectChanges();

      // 2nd column is Hora (1st is now Fecha)
      const cells = Array.from(
        el.querySelectorAll('[data-testid="price-table"] tbody tr td:nth-child(2)'),
      ).map((td) => td.textContent?.trim());
      expect(cells).toContain('02:00 (+02:00)');
      expect(cells).toContain('02:00 (+01:00)');
    });
  });
});
