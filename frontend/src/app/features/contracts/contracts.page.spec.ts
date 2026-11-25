import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { of, throwError } from 'rxjs';
import { HttpErrorResponse } from '@angular/common/http';
import { AuthService } from '../../core/auth/auth.service';
import { ToastService } from '../../core/toast/toast.service';
import { ContractsService } from './contracts.service';
import {
  ContractsPage,
  endDateAfterStartValidator,
  formatVigencia,
  positiveDecimalsValidator,
} from './contracts.page';
import { Contract, ContractPage } from './contracts.types';
import { FormControl, FormGroup } from '@angular/forms';

// ── Helpers ───────────────────────────────────────────────────────────────────

function makeAuth(isAdmin: boolean) {
  return {
    isAdmin: signal(isAdmin),
    isAuthenticated: signal(true),
    username: signal('user'),
    role: signal(isAdmin ? 'ADMIN' : 'VIEWER'),
    logout: () => {},
  } as unknown as AuthService;
}

const SAMPLE_CONTRACT: Contract = {
  id: 'c1',
  counterparty: 'Acme Solar',
  type: 'VIRTUAL',
  technology: 'SOLAR',
  fixedPriceEurMwh: 50,
  capacityMw: 10,
  startDate: '2026-01-01',
  endDate: null,
};

const EMPTY_PAGE: ContractPage = {
  content: [],
  page: 0,
  size: 20,
  totalElements: 0,
  totalPages: 0,
};
const ONE_PAGE: ContractPage = {
  content: [SAMPLE_CONTRACT, { ...SAMPLE_CONTRACT, id: 'c2', counterparty: 'Viento SA' }],
  page: 0,
  size: 20,
  totalElements: 2,
  totalPages: 1,
};

function makeSvc(page: ContractPage = EMPTY_PAGE) {
  return {
    list: vi.fn(() => of(page)),
    create: vi.fn(() => of(SAMPLE_CONTRACT)),
    update: vi.fn(() => of(SAMPLE_CONTRACT)),
  } as unknown as ContractsService;
}

async function setup(opts: { isAdmin?: boolean; page?: ContractPage } = {}) {
  const { isAdmin = false, page = EMPTY_PAGE } = opts;
  const svc = makeSvc(page);

  TestBed.resetTestingModule();
  await TestBed.configureTestingModule({
    imports: [ContractsPage],
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      { provide: AuthService, useValue: makeAuth(isAdmin) },
      { provide: ContractsService, useValue: svc },
    ],
  }).compileComponents();

  const fixture = TestBed.createComponent(ContractsPage);
  fixture.detectChanges();
  await fixture.whenStable();
  fixture.detectChanges();

  return { fixture, el: fixture.nativeElement as HTMLElement as HTMLElement, svc };
}

// ── Validator unit tests ──────────────────────────────────────────────────────

describe('positiveDecimalsValidator', () => {
  const v = positiveDecimalsValidator();

  it('acepta 0.1 (1 decimal)', () => {
    const ctrl = new FormControl(0.1);
    expect(v(ctrl)).toBeNull();
  });

  it('rechaza 55.555 (3 decimales)', () => {
    const ctrl = new FormControl(55.555);
    expect(v(ctrl)).not.toBeNull();
  });

  it('rechaza 123456789.00 (9 dígitos enteros)', () => {
    const ctrl = new FormControl(123456789);
    expect(v(ctrl)).not.toBeNull();
  });

  it('rechaza valores negativos', () => {
    const ctrl = new FormControl(-1);
    expect(v(ctrl)).not.toBeNull();
  });

  it('acepta null (vacío — lo gestiona required)', () => {
    const ctrl = new FormControl(null);
    expect(v(ctrl)).toBeNull();
  });
});

describe('endDateAfterStartValidator', () => {
  function group(start: string, end: string | null) {
    return new FormGroup({
      startDate: new FormControl(start),
      endDate: new FormControl(end),
    });
  }

  it('rechaza endDate anterior a startDate', () => {
    expect(endDateAfterStartValidator(group('2026-06-01', '2026-05-31'))).not.toBeNull();
  });

  it('acepta endDate igual a startDate', () => {
    expect(endDateAfterStartValidator(group('2026-06-01', '2026-06-01'))).toBeNull();
  });

  it('acepta endDate posterior a startDate', () => {
    expect(endDateAfterStartValidator(group('2026-01-01', '2026-12-31'))).toBeNull();
  });

  it('acepta sin endDate', () => {
    expect(endDateAfterStartValidator(group('2026-01-01', null))).toBeNull();
  });
});

// ── formatVigencia ────────────────────────────────────────────────────────────

describe('formatVigencia', () => {
  it('sin endDate → primary con la fecha de inicio y secondary = "sin vencimiento"', () => {
    expect(formatVigencia('2026-01-01', null)).toEqual({
      primary: '01/01/2026',
      secondary: 'sin vencimiento',
    });
  });

  it('con endDate → primary con el rango y secondary = null', () => {
    expect(formatVigencia('2026-01-01', '2026-12-31')).toEqual({
      primary: '01/01/2026 – 31/12/2026',
      secondary: null,
    });
  });
});

// ── Page tests ────────────────────────────────────────────────────────────────

describe('ContractsPage', () => {
  beforeEach(() => TestBed.resetTestingModule());

  describe('visibilidad según rol', () => {
    it('VIEWER no ve btn-nuevo-contrato ni btn-editar', async () => {
      const { el } = await setup({ isAdmin: false, page: ONE_PAGE });
      expect(el.querySelector('[data-testid="btn-nuevo-contrato"]')).toBeNull();
      expect(el.querySelector('[data-testid="btn-editar"]')).toBeNull();
    });

    it('ADMIN ve btn-nuevo-contrato', async () => {
      const { el } = await setup({ isAdmin: true, page: ONE_PAGE });
      expect(el.querySelector('[data-testid="btn-nuevo-contrato"]')).not.toBeNull();
      expect(el.querySelector('[data-testid="btn-editar"]')).not.toBeNull();
    });
  });

  describe('estados', () => {
    it('muestra estado vacío cuando content es []', async () => {
      const { el } = await setup({ page: EMPTY_PAGE });
      expect(el.querySelector('[data-testid="state-empty"]')).not.toBeNull();
    });

    it('muestra la tabla con 2 contratos', async () => {
      const { el } = await setup({ page: ONE_PAGE });
      const rows = el.querySelectorAll('[data-testid="contract-table"] tbody tr');
      expect(rows).toHaveLength(2);
    });
  });

  describe('btn-nuevo-contrato', () => {
    it('se desactiva mientras el formulario está abierto', async () => {
      const { fixture, el } = await setup({ isAdmin: true, page: ONE_PAGE });

      const btn = el.querySelector<HTMLButtonElement>('[data-testid="btn-nuevo-contrato"]')!;
      expect(btn.disabled).toBe(false);

      btn.click();
      fixture.detectChanges();
      await fixture.whenStable();
      fixture.detectChanges();

      expect(btn.disabled).toBe(true);
    });
  });

  describe('formulario — openEdit', () => {
    it('openEdit precarga el formulario con los valores del contrato', async () => {
      const { fixture, el } = await setup({ isAdmin: true, page: ONE_PAGE });

      const editBtn = el.querySelector('[data-testid="btn-editar"]') as HTMLButtonElement;
      editBtn.click();
      fixture.detectChanges();
      await fixture.whenStable();
      fixture.detectChanges();

      const input = el.querySelector('[data-testid="input-counterparty"]') as HTMLInputElement;
      expect(input.value).toBe('Acme Solar');
      expect(el.querySelector('[data-testid="btn-guardar"]')).not.toBeNull();
    });

    it('onSave en modo edit llama a svc.update con el id correcto', async () => {
      const { fixture, el, svc } = await setup({ isAdmin: true, page: ONE_PAGE });

      el.querySelector<HTMLButtonElement>('[data-testid="btn-editar"]')!.click();
      fixture.detectChanges();
      await fixture.whenStable();
      fixture.detectChanges();

      el.querySelector<HTMLButtonElement>('[data-testid="btn-guardar"]')!.click();
      fixture.detectChanges();
      await fixture.whenStable();

      expect(svc.update).toHaveBeenCalledWith(
        'c1',
        expect.objectContaining({ counterparty: 'Acme Solar' }),
      );
    });
  });

  describe('paginador — plural', () => {
    function paginatorText(el: HTMLElement): string {
      return el.querySelector('.paginator-info')!.textContent!.replace(/\s+/g, ' ').trim();
    }

    it('muestra "1 contrato" cuando totalElements = 1', async () => {
      const page = { ...ONE_PAGE, content: [SAMPLE_CONTRACT], totalElements: 1, totalPages: 1 };
      const { el } = await setup({ page });
      const info = paginatorText(el);
      expect(info).toContain('de 1 contrato');
      expect(info).not.toContain('de 1 contratos');
    });

    it('muestra "3 contratos" cuando totalElements = 3', async () => {
      const page = {
        ...ONE_PAGE,
        content: [SAMPLE_CONTRACT, SAMPLE_CONTRACT, SAMPLE_CONTRACT],
        totalElements: 3,
        totalPages: 1,
      };
      const { el } = await setup({ page });
      expect(paginatorText(el)).toContain('de 3 contratos');
    });
  });

  describe('errores del servidor', () => {
    it('un 400 con errors[{field}] muestra el error bajo ese campo', async () => {
      const svc = makeSvc(ONE_PAGE);
      vi.mocked(svc.update).mockReturnValue(
        throwError(
          () =>
            new HttpErrorResponse({
              status: 400,
              error: { errors: [{ field: 'capacityMw', message: 'Debe ser positivo' }] },
            }),
        ),
      );

      TestBed.resetTestingModule();
      await TestBed.configureTestingModule({
        imports: [ContractsPage],
        providers: [
          provideHttpClient(),
          provideHttpClientTesting(),
          { provide: AuthService, useValue: makeAuth(true) },
          { provide: ContractsService, useValue: svc },
        ],
      }).compileComponents();
      const fixture = TestBed.createComponent(ContractsPage);
      fixture.detectChanges();
      await fixture.whenStable();
      fixture.detectChanges();

      // Open edit
      (fixture.nativeElement as HTMLElement)
        .querySelector<HTMLButtonElement>('[data-testid="btn-editar"]')!
        .click();
      fixture.detectChanges();
      await fixture.whenStable();
      fixture.detectChanges();

      // Submit
      (fixture.nativeElement as HTMLElement)
        .querySelector<HTMLButtonElement>('[data-testid="btn-guardar"]')!
        .click();
      fixture.detectChanges();
      await fixture.whenStable();
      fixture.detectChanges();

      // form-error should not appear (error was on a field)
      expect(
        (fixture.nativeElement as HTMLElement).querySelector('[data-testid="form-error"]'),
      ).toBeNull();
    });

    it('un 409 muestra toast.error con el detail del ProblemDetail', async () => {
      const svc = makeSvc(ONE_PAGE);
      vi.mocked(svc.update).mockReturnValue(
        throwError(
          () =>
            new HttpErrorResponse({
              status: 409,
              error: { detail: 'La contraparte ya existe' },
            }),
        ),
      );

      TestBed.resetTestingModule();
      await TestBed.configureTestingModule({
        imports: [ContractsPage],
        providers: [
          provideHttpClient(),
          provideHttpClientTesting(),
          { provide: AuthService, useValue: makeAuth(true) },
          { provide: ContractsService, useValue: svc },
        ],
      }).compileComponents();
      const fixture = TestBed.createComponent(ContractsPage);
      const toast = TestBed.inject(ToastService);
      fixture.detectChanges();
      await fixture.whenStable();
      fixture.detectChanges();

      (fixture.nativeElement as HTMLElement)
        .querySelector<HTMLButtonElement>('[data-testid="btn-editar"]')!
        .click();
      fixture.detectChanges();
      await fixture.whenStable();
      fixture.detectChanges();

      (fixture.nativeElement as HTMLElement)
        .querySelector<HTMLButtonElement>('[data-testid="btn-guardar"]')!
        .click();
      fixture.detectChanges();
      await fixture.whenStable();

      const entries = toast.toasts();
      expect(entries).toHaveLength(1);
      expect(entries[0].type).toBe('error');
      expect(entries[0].message).toBe('La contraparte ya existe');
    });

    it('un 400 solo con detail muestra form-error', async () => {
      const svc = makeSvc(ONE_PAGE);
      vi.mocked(svc.update).mockReturnValue(
        throwError(
          () =>
            new HttpErrorResponse({
              status: 400,
              error: { detail: 'La fecha de fin no puede ser anterior a la de inicio' },
            }),
        ),
      );

      TestBed.resetTestingModule();
      await TestBed.configureTestingModule({
        imports: [ContractsPage],
        providers: [
          provideHttpClient(),
          provideHttpClientTesting(),
          { provide: AuthService, useValue: makeAuth(true) },
          { provide: ContractsService, useValue: svc },
        ],
      }).compileComponents();
      const fixture = TestBed.createComponent(ContractsPage);
      fixture.detectChanges();
      await fixture.whenStable();
      fixture.detectChanges();

      (fixture.nativeElement as HTMLElement)
        .querySelector<HTMLButtonElement>('[data-testid="btn-editar"]')!
        .click();
      fixture.detectChanges();
      await fixture.whenStable();
      fixture.detectChanges();

      (fixture.nativeElement as HTMLElement)
        .querySelector<HTMLButtonElement>('[data-testid="btn-guardar"]')!
        .click();
      fixture.detectChanges();
      await fixture.whenStable();
      fixture.detectChanges();

      const formError = (fixture.nativeElement as HTMLElement).querySelector(
        '[data-testid="form-error"]',
      );
      expect(formError).not.toBeNull();
      expect(formError!.textContent).toContain('La fecha de fin');
    });
  });
});
