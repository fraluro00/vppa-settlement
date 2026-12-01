import { TestBed } from '@angular/core/testing';
import { provideHttpClient, HttpErrorResponse } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { Observable, Subject, of, throwError } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { LIVE_REFRESH_DEBOUNCE_MS } from '../../core/sse/live-notifications.service';
import { StreamEvent } from '../../core/sse/notification-events';
import { NotificationStreamService } from '../../core/sse/notification-stream.service';
import { ContractsService } from '../contracts/contracts.service';
import { Contract, ContractPage } from '../contracts/contracts.types';
import { SettlementsService } from './settlements.service';
import { RunResult, Settlement, SettlementPage } from './settlements.types';
import {
  SettlementsPage,
  buildPeriod,
  completeness,
  defaultPeriod,
  formatPeriod,
  isFutureMonth,
  yearOptions,
} from './settlements.page';

// ── Fixtures ──────────────────────────────────────────────────────────────────

const VIRTUAL: Contract = {
  id: 'c1',
  counterparty: 'Acme Solar',
  type: 'VIRTUAL',
  technology: 'SOLAR',
  fixedPriceEurMwh: 50,
  capacityMw: 10,
  startDate: '2026-01-01',
  endDate: null,
};
const PAP: Contract = { ...VIRTUAL, id: 'c2', counterparty: 'Viento SA', type: 'PAY_AS_PRODUCED' };

function contractPage(...content: Contract[]): ContractPage {
  return { content, page: 0, size: 100, totalElements: content.length, totalPages: 1 };
}

const POSITIVE: Settlement = {
  id: 's1',
  contractId: 'c1',
  period: '2026-09',
  amountEur: 1234.5,
  totalEnergyMwh: 800,
  hoursSettled: 720,
  expectedHours: 720,
  complete: true,
};
const NEGATIVE: Settlement = {
  ...POSITIVE,
  id: 's2',
  period: '2026-10',
  amountEur: -987.65,
  hoursSettled: 600,
  expectedHours: 744,
  complete: false,
};

function settlementPage(...content: Settlement[]): SettlementPage {
  return { content, page: 0, size: 20, totalElements: content.length, totalPages: 1 };
}

function makeAuth(isAdmin: boolean) {
  return { isAdmin: signal(isAdmin) } as unknown as AuthService;
}

async function setup(
  opts: {
    isAdmin?: boolean;
    contracts?: Contract[];
    settlements?: Settlement[];
    run?: Observable<RunResult>;
    listContracts?: () => Observable<ContractPage>;
    list?: (contractId: string, page: number, size: number) => Observable<SettlementPage>;
  } = {},
) {
  const { isAdmin = false, contracts = [VIRTUAL, PAP], settlements = [POSITIVE, NEGATIVE] } = opts;
  const listContracts = opts.listContracts ?? (() => of(contractPage(...contracts)));
  const list = opts.list ?? (() => of(settlementPage(...settlements)));
  const contractsSvc = { list: vi.fn(listContracts) };
  const svc = {
    list: vi.fn(list),
    run: vi.fn(() => opts.run ?? of({ period: '2026-10', settled: [], skipped: [] })),
  };

  const events = new Subject<StreamEvent>();
  const reconnected = new Subject<void>();

  TestBed.resetTestingModule();
  await TestBed.configureTestingModule({
    imports: [SettlementsPage],
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      { provide: AuthService, useValue: makeAuth(isAdmin) },
      { provide: ContractsService, useValue: contractsSvc },
      { provide: SettlementsService, useValue: svc },
      {
        provide: NotificationStreamService,
        useValue: { events$: events.asObservable(), reconnected$: reconnected.asObservable() },
      },
    ],
  }).compileComponents();

  const fixture = TestBed.createComponent(SettlementsPage);
  fixture.detectChanges();
  await fixture.whenStable();
  fixture.detectChanges();
  return {
    fixture,
    el: fixture.nativeElement as HTMLElement,
    svc,
    contractsSvc,
    events,
    reconnected,
  };
}

const q = (el: HTMLElement, id: string) => el.querySelector(`[data-testid="${id}"]`);

type Fixture = Awaited<ReturnType<typeof setup>>['fixture'];

async function click(fixture: Fixture, testId: string) {
  (q(fixture.nativeElement, testId) as HTMLButtonElement).click();
  await fixture.whenStable();
  fixture.detectChanges();
}

const clickRun = (fixture: Fixture) => click(fixture, 'btn-liquidar');

function choose(fixture: Fixture, testId: string, value: string) {
  const select = q(fixture.nativeElement, testId) as HTMLSelectElement;
  select.value = value;
  select.dispatchEvent(new Event('change'));
  fixture.detectChanges();
}

const serverError = () => throwError(() => new HttpErrorResponse({ status: 500 }));

function pagedList(totalElements: number) {
  return vi.fn((_id: string, page: number, size: number) =>
    of<SettlementPage>({
      content: [POSITIVE],
      page,
      size,
      totalElements,
      totalPages: Math.ceil(totalElements / size),
    }),
  );
}

// ── Helpers ───────────────────────────────────────────────────────────────────

describe('completeness', () => {
  it('completa según Settlement.complete', () => {
    expect(completeness({ complete: true, hoursSettled: 744, expectedHours: 744 })).toEqual({
      complete: true,
      label: 'Completa',
      detail: '744 de 744 horas',
    });
  });

  it('parcial: las horas solo alimentan el texto de detalle', () => {
    expect(completeness({ complete: false, hoursSettled: 600, expectedHours: 744 })).toEqual({
      complete: false,
      label: 'Parcial',
      detail: '600 de 744 horas',
    });
  });

  it('no recalcula la completitud a partir de las horas', () => {
    expect(completeness({ complete: false, hoursSettled: 744, expectedHours: 744 }).complete).toBe(
      false,
    );
  });
});

describe('periodos', () => {
  it('formatPeriod pasa YYYY-MM a mes (con inicial mayúscula) y año en es-ES', () => {
    expect(formatPeriod('2026-10')).toBe('Octubre 2026');
  });

  it('buildPeriod rellena el mes con cero', () => {
    expect(buildPeriod(2026, 3)).toBe('2026-03');
    expect(buildPeriod(2026, 11)).toBe('2026-11');
  });

  it('defaultPeriod es el mes anterior', () => {
    expect(defaultPeriod(new Date(2026, 10, 30))).toEqual({ year: 2026, month: 10 });
  });

  it('defaultPeriod en enero salta a diciembre del año anterior', () => {
    expect(defaultPeriod(new Date(2026, 0, 15))).toEqual({ year: 2025, month: 12 });
  });

  it('isFutureMonth: solo los meses posteriores al actual', () => {
    const today = new Date(2026, 10, 30); // noviembre 2026
    expect(isFutureMonth(2026, 10, today)).toBe(false);
    expect(isFutureMonth(2026, 11, today)).toBe(false);
    expect(isFutureMonth(2026, 12, today)).toBe(true);
    expect(isFutureMonth(2027, 1, today)).toBe(true);
    expect(isFutureMonth(2025, 12, today)).toBe(false);
  });

  it('yearOptions devuelve los últimos 3 años', () => {
    expect(yearOptions(new Date(2026, 5, 1))).toEqual([2026, 2025, 2024]);
  });
});

// ── Pantalla ──────────────────────────────────────────────────────────────────

describe('SettlementsPage', () => {
  beforeEach(() => TestBed.resetTestingModule());

  it('selecciona el primer contrato y carga sus liquidaciones', async () => {
    const { svc } = await setup();
    expect(svc.list).toHaveBeenCalledWith('c1', 0, 20);
  });

  it('importe con signo explícito y sin color de valor', async () => {
    const { el } = await setup();
    const cells = Array.from(el.querySelectorAll('[data-testid="amount"]'));
    expect(cells[0].textContent?.trim()).toBe('+1.234,50 €');
    expect(cells[1].textContent?.trim()).toBe('-987,65 €');
    for (const c of cells) {
      expect(c.querySelector('.value--positive, .value--negative')).toBeNull();
      expect(c.classList.contains('value--positive')).toBe(false);
      expect(c.classList.contains('value--negative')).toBe(false);
    }
  });

  it('indicador de completitud: completa y parcial', async () => {
    const { el } = await setup();
    const badges = Array.from(el.querySelectorAll('[data-testid="completeness"]'));
    expect(badges[0].textContent?.trim()).toBe('Completa');
    expect(badges[0].classList.contains('badge--ok')).toBe(true);
    expect(badges[1].textContent?.trim()).toBe('Parcial');
    expect(badges[1].getAttribute('title')).toBe('600 de 744 horas');
    // La columna Horas ya muestra n / m.
    expect(el.querySelectorAll('tbody tr')[1].textContent).toContain('600 / 744');
    expect(badges[1].classList.contains('badge--partial')).toBe(true);
  });

  it('muestra la leyenda solo en contratos VIRTUAL', async () => {
    const virtual = await setup({ contracts: [VIRTUAL] });
    expect(q(virtual.el, 'virtual-legend')?.textContent).toContain('a favor del generador');
    expect(q(virtual.el, 'virtual-legend')?.textContent).toContain('a favor del comprador');

    const pap = await setup({ contracts: [PAP] });
    expect(q(pap.el, 'virtual-legend')).toBeNull();
  });

  it('muestra «Sin contratos» si no hay contratos', async () => {
    const { el, svc } = await setup({ contracts: [] });
    expect(q(el, 'state-no-contracts')).not.toBeNull();
    expect(svc.list).not.toHaveBeenCalled();
  });

  it('muestra estado vacío si el contrato no tiene liquidaciones', async () => {
    const { el } = await setup({ settlements: [] });
    expect(q(el, 'state-empty')).not.toBeNull();
  });

  describe('Liquidar mes', () => {
    it('oculto para VIEWER', async () => {
      const { el } = await setup({ isAdmin: false });
      expect(q(el, 'btn-liquidar')).toBeNull();
    });

    it('visible para ADMIN', async () => {
      const { el } = await setup({ isAdmin: true });
      expect(q(el, 'btn-liquidar')).not.toBeNull();
    });

    it('envía el periodo compuesto con mes y año (por defecto, el mes anterior)', async () => {
      const { fixture, svc } = await setup({ isAdmin: true });
      await clickRun(fixture);
      const { year, month } = defaultPeriod(new Date());
      expect(svc.run).toHaveBeenCalledWith(buildPeriod(year, month));
    });

    it('envía el periodo elegido en los selects', async () => {
      const { fixture, el, svc } = await setup({ isAdmin: true });
      const month = q(el, 'select-run-month') as HTMLSelectElement;
      const year = q(el, 'select-run-year') as HTMLSelectElement;
      month.value = '3';
      month.dispatchEvent(new Event('change'));
      year.value = String(new Date().getFullYear() - 1);
      year.dispatchEvent(new Event('change'));
      await clickRun(fixture);
      expect(svc.run).toHaveBeenCalledWith(`${new Date().getFullYear() - 1}-03`);
    });

    it('muestra liquidados y saltados con nombre de contraparte y motivo', async () => {
      const run: RunResult = {
        period: '2026-10',
        settled: [
          {
            contractId: 'c1',
            amountEur: 10,
            totalEnergyMwh: 1,
            hoursSettled: 744,
            expectedHours: 744,
            complete: true,
          },
        ],
        skipped: [{ contractId: 'c2', reason: 'sin vigencia en el período' }],
      };
      const { fixture, el, svc } = await setup({ isAdmin: true, run: of(run) });
      await clickRun(fixture);

      expect(q(el, 'run-settled-count')?.textContent).toContain('1 contrato liquidado');
      expect(q(el, 'run-skipped-count')?.textContent).toContain('1 saltado');
      const skipped = q(el, 'run-skipped-list')?.textContent ?? '';
      expect(skipped).toContain('Viento SA');
      expect(skipped).toContain('sin vigencia en el período');
      // El contrato seleccionado se ha liquidado: se recarga la tabla.
      expect(svc.list).toHaveBeenCalledTimes(2);
    });

    it('un 409 muestra un mensaje claro en la pantalla', async () => {
      const err = new HttpErrorResponse({
        status: 409,
        error: { detail: 'No hay precios cargados para el período 2026-10' },
      });
      const { fixture, el } = await setup({
        isAdmin: true,
        run: throwError(() => err),
      });
      await clickRun(fixture);

      expect(q(el, 'run-conflict')?.textContent).toContain('No hay precios cargados');
      expect(q(el, 'run-result')).toBeNull();
    });

    it('un 409 sin detalle usa el mensaje por defecto', async () => {
      const { fixture, el } = await setup({
        isAdmin: true,
        run: throwError(() => new HttpErrorResponse({ status: 409 })),
      });
      await clickRun(fixture);
      expect(q(el, 'run-conflict')?.textContent).toContain('No hay precios cargados para ese mes');
    });
  });

  describe('errores y Reintentar', () => {
    it('si fallan los contratos, Reintentar vuelve a pedirlos y carga las liquidaciones', async () => {
      const listContracts = vi
        .fn()
        .mockReturnValueOnce(serverError())
        .mockReturnValue(of(contractPage(VIRTUAL, PAP)));
      const { fixture, el, svc } = await setup({ listContracts });

      expect(q(el, 'state-error')).not.toBeNull();
      expect(svc.list).not.toHaveBeenCalled();

      await click(fixture, 'btn-retry');

      expect(listContracts).toHaveBeenCalledTimes(2);
      expect(svc.list).toHaveBeenCalledWith('c1', 0, 20);
      expect(q(el, 'state-error')).toBeNull();
      expect(q(el, 'settlement-table')).not.toBeNull();
    });

    it('si fallan las liquidaciones, Reintentar repite solo esa petición', async () => {
      const list = vi
        .fn()
        .mockReturnValueOnce(serverError())
        .mockReturnValue(of(settlementPage(POSITIVE)));
      const { fixture, el, svc, contractsSvc } = await setup({ list });

      expect(q(el, 'state-error')).not.toBeNull();

      await click(fixture, 'btn-retry');

      expect(contractsSvc.list).toHaveBeenCalledTimes(1);
      expect(svc.list).toHaveBeenCalledTimes(2);
      expect(svc.list).toHaveBeenLastCalledWith('c1', 0, 20);
      expect(q(el, 'settlement-table')).not.toBeNull();
    });
  });

  describe('paginación', () => {
    it('Siguiente y Anterior piden la página contigua del mismo contrato', async () => {
      const { fixture, el, svc } = await setup({ list: pagedList(45) });
      expect(q(el, 'pagination-page')?.textContent?.trim()).toBe('1 / 3');
      expect((q(el, 'pagination-prev') as HTMLButtonElement).disabled).toBe(true);

      await click(fixture, 'pagination-next');
      expect(svc.list).toHaveBeenLastCalledWith('c1', 1, 20);
      expect(q(el, 'pagination-page')?.textContent?.trim()).toBe('2 / 3');

      await click(fixture, 'pagination-prev');
      expect(svc.list).toHaveBeenLastCalledWith('c1', 0, 20);
      expect(q(el, 'pagination-page')?.textContent?.trim()).toBe('1 / 3');
    });

    it('en la última página no se puede avanzar', async () => {
      const { fixture, el } = await setup({ list: pagedList(45) });
      await click(fixture, 'pagination-next');
      await click(fixture, 'pagination-next');
      expect(q(el, 'pagination-page')?.textContent?.trim()).toBe('3 / 3');
      expect((q(el, 'pagination-next') as HTMLButtonElement).disabled).toBe(true);
    });

    it('cambiar el tamaño vuelve a la primera página con el nuevo tamaño', async () => {
      const { fixture, el, svc } = await setup({ list: pagedList(45) });
      await click(fixture, 'pagination-next');

      choose(fixture, 'page-size', '50');
      await fixture.whenStable();
      fixture.detectChanges();

      expect(svc.list).toHaveBeenLastCalledWith('c1', 0, 50);
      expect(q(el, 'pagination-page')?.textContent?.trim()).toBe('1 / 1');
    });
  });

  describe('respuestas obsoletas', () => {
    it('ignora la respuesta de un contrato anterior que llega tarde', async () => {
      const first = new Subject<SettlementPage>();
      const second = new Subject<SettlementPage>();
      const list = vi.fn().mockReturnValueOnce(first).mockReturnValueOnce(second);
      const { fixture, el } = await setup({ list });

      choose(fixture, 'select-contract', 'c2');
      second.next(settlementPage(NEGATIVE));
      first.next(settlementPage(POSITIVE)); // llega tarde: es del contrato anterior
      await fixture.whenStable();
      fixture.detectChanges();

      const amounts = Array.from(el.querySelectorAll('[data-testid="amount"]')).map((c) =>
        c.textContent?.trim(),
      );
      expect(amounts).toEqual(['-987,65 €']);
    });

    it('ignora el error de un contrato anterior que llega tarde', async () => {
      const first = new Subject<SettlementPage>();
      const second = new Subject<SettlementPage>();
      const list = vi.fn().mockReturnValueOnce(first).mockReturnValueOnce(second);
      const { fixture, el } = await setup({ list });

      choose(fixture, 'select-contract', 'c2');
      second.next(settlementPage(NEGATIVE));
      first.error(new HttpErrorResponse({ status: 500 }));
      await fixture.whenStable();
      fixture.detectChanges();

      expect(q(el, 'state-error')).toBeNull();
      expect(q(el, 'settlement-table')).not.toBeNull();
    });
  });

  describe('meses futuros', () => {
    beforeEach(() => {
      vi.useFakeTimers({ toFake: ['Date'] });
      vi.setSystemTime(new Date(2026, 10, 15)); // 15 nov 2026
    });
    afterEach(() => vi.useRealTimers());

    it('desactiva los meses posteriores al actual en el año en curso', async () => {
      const { fixture, el } = await setup({ isAdmin: true });
      choose(fixture, 'select-run-year', '2026');

      const options = Array.from((q(el, 'select-run-month') as HTMLSelectElement).options);
      expect(options.filter((o) => o.disabled).map((o) => o.value)).toEqual(['12']);
    });

    it('en años anteriores todos los meses están disponibles', async () => {
      const { fixture, el } = await setup({ isAdmin: true });
      choose(fixture, 'select-run-year', '2025');

      const options = Array.from((q(el, 'select-run-month') as HTMLSelectElement).options);
      expect(options.some((o) => o.disabled)).toBe(false);
    });

    it('al volver al año en curso, un mes futuro pasa al mes actual', async () => {
      const { fixture, svc } = await setup({ isAdmin: true });
      choose(fixture, 'select-run-year', '2025');
      choose(fixture, 'select-run-month', '12');
      choose(fixture, 'select-run-year', '2026');

      await clickRun(fixture);
      expect(svc.run).toHaveBeenCalledWith('2026-11');
    });
  });

  describe('liquidaciones en vivo', () => {
    const settlementEvent = (contractId: string): StreamEvent => ({
      type: 'settlement',
      payload: {
        settlementId: 's9',
        contractId,
        period: '2026-11',
        amountEur: 10,
        totalEnergyMwh: 2,
        hoursSettled: 744,
        expectedHours: 744,
      },
    });

    // rxjs compara con Date.now(): hay que falsear también la fecha.
    beforeEach(() => vi.useFakeTimers());
    afterEach(() => vi.useRealTimers());

    it('recarga la página actual sin esqueleto cuando se liquida el contrato abierto', async () => {
      const pending = new Subject<SettlementPage>();
      const list = vi.fn().mockReturnValueOnce(of(settlementPage(POSITIVE))).mockReturnValue(pending);
      const { events, svc, el, fixture } = await setup({ list });
      expect(svc.list).toHaveBeenCalledTimes(1);

      events.next(settlementEvent('c1'));
      await vi.advanceTimersByTimeAsync(LIVE_REFRESH_DEBOUNCE_MS);
      fixture.detectChanges();

      expect(svc.list).toHaveBeenCalledTimes(2);
      expect(svc.list).toHaveBeenLastCalledWith('c1', 0, 20);
      expect(q(el, 'settlement-table')).not.toBeNull(); // la tabla no se sustituye por el esqueleto

      pending.next(settlementPage(NEGATIVE, POSITIVE));
      fixture.detectChanges();
      expect(q(el, 'settlement-table')!.querySelectorAll('tbody tr')).toHaveLength(2);
    });

    it('una ráfaga de liquidaciones del contrato abierto recarga una sola vez', async () => {
      const { events, svc } = await setup();
      events.next(settlementEvent('c1'));
      events.next(settlementEvent('c1'));
      await vi.advanceTimersByTimeAsync(200);
      events.next(settlementEvent('c1'));
      await vi.advanceTimersByTimeAsync(LIVE_REFRESH_DEBOUNCE_MS);
      expect(svc.list).toHaveBeenCalledTimes(2);
    });

    it('ignora las liquidaciones de otros contratos', async () => {
      const { events, svc } = await setup();
      events.next(settlementEvent('c2'));
      await vi.advanceTimersByTimeAsync(LIVE_REFRESH_DEBOUNCE_MS);
      expect(svc.list).toHaveBeenCalledTimes(1);
    });

    it('ignora los eventos de alertas', async () => {
      const { events, svc } = await setup();
      events.next({
        type: 'alert.triggered',
        payload: {
          alertId: 'a1',
          direction: 'ABOVE',
          thresholdEurMwh: 1,
          triggeredHours: 1,
          firstHour: '2026-11-30T19:00:00Z',
          peakPrice: 2,
        },
      });
      await vi.advanceTimersByTimeAsync(LIVE_REFRESH_DEBOUNCE_MS);
      expect(svc.list).toHaveBeenCalledTimes(1);
    });
  });

  describe('reconexión del stream', () => {
    it('al reconectar recarga la página actual sin esqueleto', async () => {
      const pending = new Subject<SettlementPage>();
      const list = vi.fn().mockReturnValueOnce(of(settlementPage(POSITIVE))).mockReturnValue(pending);
      const { reconnected, svc, el, fixture } = await setup({ list });
      expect(svc.list).toHaveBeenCalledTimes(1);

      reconnected.next();
      fixture.detectChanges();

      expect(svc.list).toHaveBeenCalledTimes(2);
      expect(svc.list).toHaveBeenLastCalledWith('c1', 0, 20);
      expect(q(el, 'settlement-table')).not.toBeNull();

      pending.next(settlementPage(NEGATIVE, POSITIVE));
      fixture.detectChanges();
      expect(q(el, 'settlement-table')!.querySelectorAll('tbody tr')).toHaveLength(2);
    });

    it('recarga la página que el usuario está leyendo', async () => {
      const list = vi.fn((_id: string, p: number, size: number) =>
        of({ content: [POSITIVE], page: p, size, totalElements: 45, totalPages: 3 }),
      );
      const { reconnected, svc, el, fixture } = await setup({ list });
      (q(el, 'pagination-next') as HTMLButtonElement).click();
      fixture.detectChanges();
      expect(svc.list).toHaveBeenLastCalledWith('c1', 1, 20);

      reconnected.next();

      expect(svc.list).toHaveBeenCalledTimes(3);
      expect(svc.list).toHaveBeenLastCalledWith('c1', 1, 20);
    });

    it('con el stream recién abierto y sin contrato elegido no hace peticiones', async () => {
      const { reconnected, svc } = await setup({ contracts: [] });
      reconnected.next();
      expect(svc.list).not.toHaveBeenCalled();
    });
  });
});
