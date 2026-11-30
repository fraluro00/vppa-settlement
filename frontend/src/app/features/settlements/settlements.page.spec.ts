import { TestBed } from '@angular/core/testing';
import { provideHttpClient, HttpErrorResponse } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { Observable, of, throwError } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { ToastService } from '../../core/toast/toast.service';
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
  } = {},
) {
  const { isAdmin = false, contracts = [VIRTUAL, PAP], settlements = [POSITIVE, NEGATIVE] } = opts;
  const contractsSvc = { list: vi.fn(() => of(contractPage(...contracts))) };
  const svc = {
    list: vi.fn(() => of(settlementPage(...settlements))),
    run: vi.fn(() => opts.run ?? of({ period: '2026-10', settled: [], skipped: [] })),
  };
  const toast = { error: vi.fn(), success: vi.fn() };

  TestBed.resetTestingModule();
  await TestBed.configureTestingModule({
    imports: [SettlementsPage],
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      { provide: AuthService, useValue: makeAuth(isAdmin) },
      { provide: ContractsService, useValue: contractsSvc },
      { provide: SettlementsService, useValue: svc },
      { provide: ToastService, useValue: toast },
    ],
  }).compileComponents();

  const fixture = TestBed.createComponent(SettlementsPage);
  fixture.detectChanges();
  await fixture.whenStable();
  fixture.detectChanges();
  return { fixture, el: fixture.nativeElement as HTMLElement, svc, contractsSvc, toast };
}

const q = (el: HTMLElement, id: string) => el.querySelector(`[data-testid="${id}"]`);

async function clickRun(fixture: Awaited<ReturnType<typeof setup>>['fixture']) {
  (q(fixture.nativeElement, 'btn-liquidar') as HTMLButtonElement).click();
  await fixture.whenStable();
  fixture.detectChanges();
}

// ── Helpers ───────────────────────────────────────────────────────────────────

describe('completeness', () => {
  it('completa cuando se liquidaron todas las horas esperadas', () => {
    expect(completeness({ hoursSettled: 744, expectedHours: 744 })).toEqual({
      complete: true,
      label: 'Completa',
    });
  });

  it('parcial cuando faltan horas por liquidar', () => {
    expect(completeness({ hoursSettled: 600, expectedHours: 744 })).toEqual({
      complete: false,
      label: 'Parcial',
    });
  });

  it('parcial con 0 horas liquidadas', () => {
    expect(completeness({ hoursSettled: 0, expectedHours: 744 })).toEqual({
      complete: false,
      label: 'Parcial',
    });
  });
});

describe('periodos', () => {
  it('formatPeriod pasa YYYY-MM a mes y año en es-ES', () => {
    expect(formatPeriod('2026-10')).toBe('octubre 2026');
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

    it('un 409 muestra un mensaje claro y no un toast', async () => {
      const err = new HttpErrorResponse({
        status: 409,
        error: { detail: 'No hay precios cargados para el período 2026-10' },
      });
      const { fixture, el, toast } = await setup({
        isAdmin: true,
        run: throwError(() => err),
      });
      await clickRun(fixture);

      expect(q(el, 'run-conflict')?.textContent).toContain('No hay precios cargados');
      expect(q(el, 'run-result')).toBeNull();
      expect(toast.error).not.toHaveBeenCalled();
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
});
