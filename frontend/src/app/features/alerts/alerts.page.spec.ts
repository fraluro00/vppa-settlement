import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { Observable, Subject, of, throwError } from 'rxjs';
import { MAX_PAGE_SIZE } from '../../core/pagination/page-limits';
import { LIVE_REFRESH_DEBOUNCE_MS } from '../../core/sse/live-notifications.service';
import { StreamEvent } from '../../core/sse/notification-events';
import { NotificationStreamService } from '../../core/sse/notification-stream.service';
import { ToastService } from '../../core/toast/toast.service';
import { AlertsService } from './alerts.service';
import { Page } from '../../core/api/page';
import { AlertNotification, PriceAlert } from './alerts.types';
import { AlertsPage, describeAlert, directionLabel } from './alerts.page';

// ── Fixtures ──────────────────────────────────────────────────────────────────

const A1: PriceAlert = {
  id: 'a1a1a1a1-0000-0000-0000-000000000001',
  owner: 'viewer',
  thresholdEurMwh: 150,
  direction: 'ABOVE',
  active: true,
};
const A2: PriceAlert = {
  id: 'a2a2a2a2-0000-0000-0000-000000000002',
  owner: 'viewer',
  thresholdEurMwh: -0.25,
  direction: 'BELOW',
  active: false,
};

const N1: AlertNotification = {
  id: 'n1',
  alertId: A1.id,
  hour: '2026-11-30T19:00:00Z', // 20:00 en Madrid
  priceEurMwh: 160.5,
  direction: 'ABOVE',
};
const N_ORPHAN: AlertNotification = {
  id: 'n2',
  alertId: 'abcdef12-0000-0000-0000-00000000ffff',
  hour: '2026-07-01T10:00:00Z',
  priceEurMwh: 1234.5,
  direction: 'BELOW',
};

function page<T>(content: T[], p = 0, size = 20, totalElements = content.length): Page<T> {
  return {
    content,
    page: p,
    size,
    totalElements,
    totalPages: Math.ceil(totalElements / size),
  };
}

// ── Setup ─────────────────────────────────────────────────────────────────────

type Mocks = {
  list?: (page: number, size: number) => Observable<Page<PriceAlert>>;
  notifications?: (page: number, size: number) => Observable<Page<AlertNotification>>;
  create?: () => Observable<PriceAlert>;
  delete?: () => Observable<void>;
};

const attached: HTMLElement[] = [];

async function setup(mocks: Mocks = {}) {
  const svc = {
    list: vi.fn(mocks.list ?? (() => of(page([A1, A2])))),
    notifications: vi.fn(mocks.notifications ?? (() => of(page([N1, N_ORPHAN])))),
    create: vi.fn(mocks.create ?? (() => of(A1))),
    delete: vi.fn(mocks.delete ?? (() => of(undefined as void))),
  };
  const toast = { success: vi.fn(), error: vi.fn() };
  const events = new Subject<StreamEvent>();
  const reconnected = new Subject<void>();

  TestBed.resetTestingModule();
  await TestBed.configureTestingModule({
    imports: [AlertsPage],
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      { provide: AlertsService, useValue: svc },
      { provide: ToastService, useValue: toast },
      {
        provide: NotificationStreamService,
        useValue: { events$: events.asObservable(), reconnected$: reconnected.asObservable() },
      },
    ],
  }).compileComponents();

  const fixture = TestBed.createComponent(AlertsPage);
  const el = fixture.nativeElement as HTMLElement;
  document.body.appendChild(el); // el foco solo funciona en el documento
  attached.push(el);
  fixture.detectChanges();
  await fixture.whenStable();
  fixture.detectChanges();

  const q = (id: string, root: ParentNode = el) =>
    root.querySelector(`[data-testid="${id}"]`) as HTMLElement | null;
  const section = (id: 'alerts-section' | 'notifications-section') => q(id)!;
  const flush = async () => {
    await fixture.whenStable();
    fixture.detectChanges();
  };
  const click = async (target: HTMLElement | null) => {
    target!.click();
    await flush();
  };
  const type = async (testId: string, value: string) => {
    const input = q(testId) as HTMLInputElement;
    input.value = value;
    input.dispatchEvent(new Event('input'));
    await flush();
  };
  const choose = async (testId: string, value: string) => {
    const select = q(testId) as HTMLSelectElement;
    select.value = value;
    select.dispatchEvent(new Event('change'));
    await flush();
  };
  const submit = async () => click(q('btn-crear'));
  const pressEscape = async () => {
    (document.activeElement as HTMLElement).dispatchEvent(
      new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }),
    );
    await flush();
  };

  return {
    fixture,
    el,
    svc,
    toast,
    events,
    reconnected,
    q,
    section,
    click,
    type,
    choose,
    submit,
    pressEscape,
    flush,
  };
}

afterEach(() => {
  while (attached.length) attached.pop()!.remove();
});

// ── Helpers ───────────────────────────────────────────────────────────────────

describe('directionLabel', () => {
  it('describe lo que hace AlertEvaluator: ≥ por encima, ≤ por debajo', () => {
    expect(directionLabel('ABOVE')).toBe('Por encima (≥)');
    expect(directionLabel('BELOW')).toBe('Por debajo (≤)');
  });
});

describe('describeAlert', () => {
  const lookup = new Map([[A1.id, A1]]);

  it('con la alerta en la búsqueda: dirección y umbral', () => {
    expect(describeAlert(N1, lookup)).toBe('Por encima (≥) 150,00 €/MWh');
  });

  it('sin la alerta: dirección e id corto', () => {
    expect(describeAlert(N_ORPHAN, lookup)).toBe('Por debajo (≤) · alerta abcdef12');
  });
});

// ── Pantalla ──────────────────────────────────────────────────────────────────

describe('AlertsPage', () => {
  beforeEach(() => TestBed.resetTestingModule());

  describe('disposición', () => {
    const before = (a: Element, b: Element) =>
      Boolean(a.compareDocumentPosition(b) & Node.DOCUMENT_POSITION_FOLLOWING);

    it('en el DOM van la lista y el historial, en la misma columna, antes que el alta', async () => {
      const { q, section } = await setup();
      const alerts = section('alerts-section');
      const history = section('notifications-section');
      expect(before(alerts, history)).toBe(true);
      expect(before(history, q('new-alert')!)).toBe(true);
      expect(alerts.parentElement).toBe(history.parentElement);
      expect(alerts.parentElement!.classList.contains('alerts-main')).toBe(true);
    });

    it('Mis alertas reparte 4 columnas por igual con layout fijo', async () => {
      const { q } = await setup();
      const table = q('alerts-table')!;
      expect(table.classList.contains('table--fixed')).toBe(true);
      expect(table.classList.contains('cols-4')).toBe(true);
      expect(Array.from(table.querySelectorAll('thead th')).map((th) => th.textContent?.trim())).toEqual(
        ['Dirección', 'Umbral', 'Estado', 'Acciones'],
      );
    });

    it('el historial reparte 3 columnas por igual con layout fijo', async () => {
      const { q } = await setup();
      const table = q('notifications-table')!;
      expect(table.classList.contains('table--fixed')).toBe(true);
      expect(table.classList.contains('cols-3')).toBe(true);
      expect(Array.from(table.querySelectorAll('thead th')).map((th) => th.textContent?.trim())).toEqual(
        ['Hora', 'Precio', 'Alerta'],
      );
    });

    it('las cifras y su cabecera van alineadas a la derecha', async () => {
      const { q } = await setup();
      for (const [testId, column] of [['alerts-table', 1], ['notifications-table', 1]] as const) {
        const table = q(testId)!;
        expect(table.querySelectorAll('thead th')[column].classList.contains('col-right')).toBe(true);
        for (const row of Array.from(table.querySelectorAll('tbody tr'))) {
          expect(row.children[column].classList.contains('col-right')).toBe(true);
        }
      }
    });

    it('cada celda de datos lleva su title para leer el texto recortado', async () => {
      const { q } = await setup();
      const cells = (testId: string) =>
        Array.from(q(testId)!.querySelectorAll('tbody tr:not(.confirm-row)')).flatMap((row) =>
          Array.from(row.children).filter((td) => !td.classList.contains('actions-cell')),
        );
      for (const td of [...cells('alerts-table'), ...cells('notifications-table')]) {
        expect(td.getAttribute('title')?.length, td.outerHTML).toBeGreaterThan(0);
      }
      const first = q('alerts-table')!.querySelector('tbody tr')!.children;
      expect(first[0].getAttribute('title')).toBe('Por encima (≥)');
      expect(first[1].getAttribute('title')).toBe('150,00 €/MWh');
      expect(first[2].getAttribute('title')).toBe('Activa');
    });

    it('el título «Nueva alerta» va fuera de la tarjeta, como «Mis alertas»', async () => {
      const { q, section } = await setup();
      const title = q('new-alert')!.querySelector('h2')!;
      expect(title.textContent?.trim()).toBe('Nueva alerta');
      expect(title.closest('.card')).toBeNull();
      expect(section('alerts-section').querySelector('h2')!.closest('.card')).toBeNull();
      expect(q('new-alert')!.querySelector('.card form')).not.toBeNull();
    });
  });

  describe('listado de alertas', () => {
    it('ordena las columnas: Dirección, Umbral, Estado y acciones', async () => {
      const { section } = await setup();
      const headers = Array.from(section('alerts-section').querySelectorAll('thead th')).map((th) =>
        th.textContent?.trim(),
      );
      expect(headers).toEqual(['Dirección', 'Umbral', 'Estado', 'Acciones']);

      const cells = Array.from(section('alerts-section').querySelector('tbody tr')!.children).map(
        (td) => td.textContent?.replace(/\s+/g, ' ').trim(),
      );
      expect(cells.slice(0, 3)).toEqual(['Por encima (≥)', '150,00 €/MWh', 'Activa']);
    });

    it('muestra umbral, dirección y estado', async () => {
      const { section } = await setup();
      const rows = section('alerts-section').querySelectorAll('tbody tr');
      expect(rows).toHaveLength(2);
      expect(rows[0].textContent).toContain('150,00 €/MWh');
      expect(rows[0].textContent).toContain('Por encima (≥)');
      expect(rows[0].textContent).toContain('Activa');
      expect(rows[1].textContent).toContain('-0,25 €/MWh');
      expect(rows[1].textContent).toContain('Por debajo (≤)');
      expect(rows[1].textContent).toContain('Inactiva');
    });

    it('pide la primera página con el tamaño por defecto y la búsqueda con el tope del backend', async () => {
      const { svc } = await setup();
      expect(svc.list).toHaveBeenCalledWith(0, 20);
      expect(svc.list).toHaveBeenCalledWith(0, MAX_PAGE_SIZE);
    });

    it('sin alertas muestra el estado vacío', async () => {
      const { q } = await setup({ list: () => of(page<PriceAlert>([])) });
      expect(q('alerts-empty')).not.toBeNull();
    });

    it('si falla, muestra el error y Reintentar vuelve a pedir la página', async () => {
      const list = vi
        .fn()
        .mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 500 })))
        .mockReturnValue(of(page([A1])));
      const { q, click, svc } = await setup({ list });
      expect(q('alerts-error')).not.toBeNull();
      expect(q('notifications-error')).toBeNull();

      await click(q('btn-retry-alerts'));

      expect(q('alerts-error')).toBeNull();
      expect(q('alerts-table')).not.toBeNull();
      expect(svc.list).toHaveBeenCalledWith(0, 20);
    });

    it('Siguiente pide la página contigua', async () => {
      const list = vi.fn((p: number, size: number) => of(page([A1], p, size, 45)));
      const { section, click, svc } = await setup({ list });
      await click(section('alerts-section').querySelector('[data-testid="pagination-next"]'));
      expect(svc.list).toHaveBeenLastCalledWith(1, 20);
    });
  });

  describe('alta', () => {
    it('el umbral es obligatorio', async () => {
      const { q, submit, svc } = await setup();
      await submit();
      expect(q('error-threshold')?.textContent).toContain('El umbral es obligatorio.');
      expect(svc.create).not.toHaveBeenCalled();
    });

    it('acepta un umbral negativo (-0,25)', async () => {
      const { type, submit, svc } = await setup();
      await type('input-threshold', '-0.25');
      await submit();
      expect(svc.create).toHaveBeenCalledWith({ thresholdEurMwh: -0.25, direction: 'ABOVE' });
    });

    it('acepta el cero', async () => {
      const { type, submit, svc } = await setup();
      await type('input-threshold', '0');
      await submit();
      expect(svc.create).toHaveBeenCalledWith({ thresholdEurMwh: 0, direction: 'ABOVE' });
    });

    it('rechaza 9 dígitos enteros (123456789)', async () => {
      const { q, type, submit, svc } = await setup();
      await type('input-threshold', '123456789');
      await submit();
      expect(q('error-threshold')?.textContent).toContain(
        'Máximo 2 decimales y 8 dígitos enteros.',
      );
      expect(svc.create).not.toHaveBeenCalled();
    });

    it('rechaza más de 2 decimales', async () => {
      const { q, type, submit, svc } = await setup();
      await type('input-threshold', '10.123');
      await submit();
      expect(q('error-threshold')).not.toBeNull();
      expect(svc.create).not.toHaveBeenCalled();
    });

    it('ofrece las dos direcciones con su símbolo, por encima por defecto', async () => {
      const { q } = await setup();
      const select = q('select-direction') as HTMLSelectElement;
      expect(Array.from(select.options).map((o) => o.textContent?.trim())).toEqual([
        'Por encima (≥)',
        'Por debajo (≤)',
      ]);
      expect(select.value).toBe('ABOVE');
    });

    it('envía la dirección elegida', async () => {
      const { type, choose, submit, svc } = await setup();
      await type('input-threshold', '30');
      await choose('select-direction', 'BELOW');
      await submit();
      expect(svc.create).toHaveBeenCalledWith({ thresholdEurMwh: 30, direction: 'BELOW' });
    });

    it('al crear: avisa, vacía el formulario y recarga la primera página', async () => {
      const { q, type, submit, svc, toast } = await setup();
      await type('input-threshold', '99.5');
      await submit();

      expect(toast.success).toHaveBeenCalledWith('Alerta creada.');
      expect((q('input-threshold') as HTMLInputElement).value).toBe('');
      expect(svc.list).toHaveBeenCalledTimes(4); // carga inicial + búsqueda, y de nuevo tras crear
      expect(svc.list).toHaveBeenLastCalledWith(0, MAX_PAGE_SIZE);
    });

    it('un 400 del servidor se muestra en el campo', async () => {
      const err = new HttpErrorResponse({
        status: 400,
        error: { errors: [{ field: 'thresholdEurMwh', message: 'Umbral fuera de rango' }] },
      });
      const { q, type, submit, toast } = await setup({ create: () => throwError(() => err) });
      await type('input-threshold', '10');
      await submit();
      expect(q('error-threshold')?.textContent).toContain('Umbral fuera de rango');
      expect(toast.success).not.toHaveBeenCalled();
    });
  });

  describe('máximo de alertas', () => {
    it('un 409 al crear muestra el mensaje del servidor junto al formulario', async () => {
      const err = new HttpErrorResponse({
        status: 409,
        error: { detail: 'Has alcanzado el máximo de 50 alertas. Borra alguna para crear otra.' },
      });
      const { q, type, submit, toast } = await setup({ create: () => throwError(() => err) });
      await type('input-threshold', '10');
      await submit();

      expect(q('form-error')?.textContent).toContain('máximo de 50 alertas');
      expect(toast.success).not.toHaveBeenCalled();
    });

    it('un 409 sin detalle usa un mensaje propio', async () => {
      const err = new HttpErrorResponse({ status: 409, error: {} });
      const { q, type, submit } = await setup({ create: () => throwError(() => err) });
      await type('input-threshold', '10');
      await submit();

      expect(q('form-error')?.textContent).toContain('máximo de alertas');
    });
  });

  describe('borrado', () => {
    const borrar = (section: HTMLElement, index = 0) =>
      section.querySelectorAll<HTMLElement>('[data-testid="btn-borrar"]')[index];

    it('pide confirmación y no borra todavía', async () => {
      const { section, click, q, svc } = await setup();
      await click(borrar(section('alerts-section')));

      expect(q('btn-confirm-delete')).not.toBeNull();
      expect(section('alerts-section').textContent).toContain(
        '¿Borrar? También se borran sus avisos.',
      );
      expect(svc.delete).not.toHaveBeenCalled();
    });

    it('al abrir la confirmación el foco va a Cancelar', async () => {
      const { section, click, q } = await setup();
      await click(borrar(section('alerts-section')));
      expect(document.activeElement).toBe(q('btn-cancel-delete'));
    });

    it('Cancelar cierra la confirmación, devuelve el foco a Borrar y no borra', async () => {
      const { section, click, q, svc } = await setup();
      await click(borrar(section('alerts-section')));
      await click(q('btn-cancel-delete'));

      expect(q('btn-confirm-delete')).toBeNull();
      expect(document.activeElement).toBe(borrar(section('alerts-section')));
      expect(svc.delete).not.toHaveBeenCalled();
    });

    it('Escape cancela la confirmación y devuelve el foco al botón Borrar de esa fila', async () => {
      const { section, click, q, pressEscape, svc } = await setup();
      await click(borrar(section('alerts-section'), 1));
      expect(document.activeElement).toBe(q('btn-cancel-delete'));

      await pressEscape();

      expect(q('btn-confirm-delete')).toBeNull();
      expect(document.activeElement).toBe(borrar(section('alerts-section'), 1));
      expect(svc.delete).not.toHaveBeenCalled();
    });

    it('solo hay una confirmación abierta a la vez y va bajo su alerta', async () => {
      const { section, click } = await setup();
      await click(borrar(section('alerts-section'), 0));
      await click(borrar(section('alerts-section'), 1)); // abrir otra cierra la anterior

      const confirms = section('alerts-section').querySelectorAll('[data-testid="btn-confirm-delete"]');
      expect(confirms).toHaveLength(1);
      const rows = Array.from(section('alerts-section').querySelectorAll('tbody tr'));
      const confirmRow = rows.find((r) => r.classList.contains('confirm-row'))!;
      expect(rows.indexOf(confirmRow)).toBe(2); // tras la segunda alerta (filas 0 y 1)
      expect(borrar(section('alerts-section'), 1).getAttribute('aria-expanded')).toBe('true');
    });

    it('al confirmar borra la alerta, avisa y recarga alertas, avisos y búsqueda', async () => {
      const { section, click, q, svc, toast } = await setup();
      await click(borrar(section('alerts-section'), 0));
      await click(q('btn-confirm-delete'));

      expect(svc.delete).toHaveBeenCalledWith(A1.id);
      expect(toast.success).toHaveBeenCalledWith('Alerta borrada.');
      expect(svc.list).toHaveBeenCalledTimes(4);
      expect(svc.notifications).toHaveBeenCalledTimes(2); // sus avisos se borran también
      expect(q('btn-confirm-delete')).toBeNull();
    });

    it('tras borrar, el foco vuelve al título de la lista', async () => {
      const { section, click, q } = await setup();
      await click(borrar(section('alerts-section'), 0));
      await click(q('btn-confirm-delete'));
      expect(document.activeElement).toBe(q('alerts-section')!.querySelector('h2'));
    });

    it('si se borra la última alerta de una página, retrocede a la anterior', async () => {
      const list = vi.fn((p: number, size: number) =>
        of(p === 0 ? page([A1], 0, size, 21) : page([A2], 1, size, 21)),
      );
      const { section, click, q, svc } = await setup({ list });
      await click(section('alerts-section').querySelector('[data-testid="pagination-next"]'));
      await click(borrar(section('alerts-section'), 0));
      await click(q('btn-confirm-delete'));
      const calls = svc.list.mock.calls.filter(([, size]) => size === 20).map(([p]) => p);
      expect(calls.at(-1)).toBe(0);
    });

    it('un 404 avisa de que la alerta ya no existe y recarga', async () => {
      const err = new HttpErrorResponse({ status: 404, error: { detail: 'Alerta no encontrada' } });
      const { section, click, q, svc, toast } = await setup({
        delete: () => throwError(() => err),
      });
      await click(borrar(section('alerts-section'), 0));
      await click(q('btn-confirm-delete'));

      expect(toast.error).toHaveBeenCalledWith('Alerta no encontrada');
      expect(q('btn-confirm-delete')).toBeNull();
      expect(svc.list).toHaveBeenCalledTimes(4);
    });
  });

  describe('historial de avisos', () => {
    it('muestra hora de Madrid, precio y la alerta que lo disparó', async () => {
      const { section } = await setup();
      const rows = section('notifications-section').querySelectorAll('tbody tr');
      expect(rows).toHaveLength(2);
      expect(rows[0].textContent).toContain('30/11/2026 20:00');
      expect(rows[0].textContent).toContain('160,50 €/MWh');
      expect(rows[0].textContent).toContain('Por encima (≥) 150,00 €/MWh');
    });

    it('si la alerta no está en la búsqueda, usa dirección e id corto', async () => {
      const { section } = await setup();
      const rows = section('notifications-section').querySelectorAll('tbody tr');
      expect(rows[1].textContent).toContain('01/07/2026 12:00');
      expect(rows[1].textContent).toContain('1.234,50 €/MWh');
      expect(rows[1].textContent).toContain('Por debajo (≤) · alerta abcdef12');
    });

    it('sin avisos muestra el estado vacío', async () => {
      const { q } = await setup({ notifications: () => of(page<AlertNotification>([])) });
      expect(q('notifications-empty')).not.toBeNull();
    });

    it('un fallo del historial no afecta a las alertas y Reintentar lo recarga', async () => {
      const notifications = vi
        .fn()
        .mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 500 })))
        .mockReturnValue(of(page([N1])));
      const { q, click } = await setup({ notifications });
      expect(q('notifications-error')).not.toBeNull();
      expect(q('alerts-table')).not.toBeNull();

      await click(q('btn-retry-notifications'));

      expect(q('notifications-error')).toBeNull();
      expect(q('notifications-table')).not.toBeNull();
    });

    it('si falla la búsqueda de alertas, el historial sigue mostrándose con el respaldo', async () => {
      const list = vi
        .fn()
        .mockReturnValueOnce(of(page([A1]))) // tabla
        .mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 500 }))); // búsqueda
      const { section } = await setup({ list });
      const rows = section('notifications-section').querySelectorAll('tbody tr');
      expect(rows[0].textContent).toContain('Por encima (≥) · alerta a1a1a1a1');
    });

    it('Siguiente pide la página contigua de avisos', async () => {
      const notifications = vi.fn((p: number, size: number) => of(page([N1], p, size, 45)));
      const { section, click, svc } = await setup({ notifications });
      await click(
        section('notifications-section').querySelector('[data-testid="pagination-next"]'),
      );
      expect(svc.notifications).toHaveBeenLastCalledWith(1, 20);
    });
  });

  describe('avisos en vivo', () => {
    const alertEvent: StreamEvent = {
      type: 'alert.triggered',
      payload: {
        alertId: 'a1',
        direction: 'ABOVE',
        thresholdEurMwh: 150,
        triggeredHours: 2,
        firstHour: '2026-11-30T19:00:00Z',
        peakPrice: 282.34,
      },
    };

    // rxjs compara con Date.now(): hay que falsear también la fecha.
    beforeEach(() => vi.useFakeTimers());
    afterEach(() => vi.useRealTimers());

    it('al llegar un aviso recarga el historial sin sustituir la tabla por el esqueleto', async () => {
      const pending = new Subject<Page<AlertNotification>>();
      const notifications = vi.fn().mockReturnValueOnce(of(page([N1]))).mockReturnValue(pending);
      const { events, svc, q, fixture } = await setup({ notifications });
      expect(svc.notifications).toHaveBeenCalledTimes(1);

      events.next(alertEvent);
      await vi.advanceTimersByTimeAsync(LIVE_REFRESH_DEBOUNCE_MS);
      fixture.detectChanges();

      expect(svc.notifications).toHaveBeenCalledTimes(2);
      expect(svc.notifications).toHaveBeenLastCalledWith(0, 20);
      expect(q('notifications-table')).not.toBeNull(); // la tabla sigue visible mientras carga

      pending.next(page([N_ORPHAN, N1]));
      fixture.detectChanges();
      expect(q('notifications-table')!.querySelectorAll('tbody tr')).toHaveLength(2);
    });

    it('una ráfaga de avisos recarga el historial una sola vez', async () => {
      const { events, svc } = await setup();
      events.next(alertEvent);
      events.next(alertEvent);
      await vi.advanceTimersByTimeAsync(200);
      events.next(alertEvent);
      await vi.advanceTimersByTimeAsync(LIVE_REFRESH_DEBOUNCE_MS);

      expect(svc.notifications).toHaveBeenCalledTimes(2); // carga inicial + una recarga
    });

    it('no recarga si el usuario está leyendo otra página del historial', async () => {
      const notifications = vi.fn((p: number, size: number) => of(page([N1], p, size, 45)));
      const { events, svc, section, fixture } = await setup({ notifications });
      (
        section('notifications-section').querySelector(
          '[data-testid="pagination-next"]',
        ) as HTMLButtonElement
      ).click();
      await vi.advanceTimersByTimeAsync(0);
      fixture.detectChanges();
      expect(svc.notifications).toHaveBeenCalledTimes(2);

      events.next(alertEvent);
      await vi.advanceTimersByTimeAsync(LIVE_REFRESH_DEBOUNCE_MS);

      expect(svc.notifications).toHaveBeenCalledTimes(2);
    });

    it('ignora los eventos que no son de alertas', async () => {
      const { events, svc } = await setup();
      events.next({
        type: 'settlement',
        payload: {
          settlementId: 's1',
          contractId: 'c1',
          period: '2026-11',
          amountEur: 1,
          totalEnergyMwh: 1,
          hoursSettled: 1,
          expectedHours: 1,
        },
      });
      await vi.advanceTimersByTimeAsync(LIVE_REFRESH_DEBOUNCE_MS);
      expect(svc.notifications).toHaveBeenCalledTimes(1);
    });
  });

  describe('reconexión del stream', () => {
    it('al reconectar recarga en silencio la primera página del historial', async () => {
      const pending = new Subject<Page<AlertNotification>>();
      const notifications = vi.fn().mockReturnValueOnce(of(page([N1]))).mockReturnValue(pending);
      const { reconnected, svc, q, fixture } = await setup({ notifications });
      expect(svc.notifications).toHaveBeenCalledTimes(1);

      reconnected.next();
      fixture.detectChanges();

      expect(svc.notifications).toHaveBeenCalledTimes(2);
      expect(svc.notifications).toHaveBeenLastCalledWith(0, 20);
      expect(q('notifications-table')).not.toBeNull(); // sin esqueleto mientras carga

      pending.next(page([N_ORPHAN, N1]));
      fixture.detectChanges();
      expect(q('notifications-table')!.querySelectorAll('tbody tr')).toHaveLength(2);
    });

    it('recarga la página que el usuario está leyendo, no la primera', async () => {
      const notifications = vi.fn((p: number, size: number) => of(page([N1], p, size, 45)));
      const { reconnected, svc, section, click } = await setup({ notifications });
      await click(
        section('notifications-section').querySelector('[data-testid="pagination-next"]'),
      );
      expect(svc.notifications).toHaveBeenLastCalledWith(1, 20);

      reconnected.next();

      expect(svc.notifications).toHaveBeenCalledTimes(3);
      expect(svc.notifications).toHaveBeenLastCalledWith(1, 20);
    });

    it('si la recarga falla, el historial muestra el error con su Reintentar', async () => {
      const notifications = vi
        .fn()
        .mockReturnValueOnce(of(page([N1])))
        .mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 500 })));
      const { reconnected, q, fixture } = await setup({ notifications });

      reconnected.next();
      fixture.detectChanges();

      expect(q('notifications-error')).not.toBeNull();
    });

    it('no recarga la tabla de alertas, que no cambia con los eventos', async () => {
      const { reconnected, svc } = await setup();
      const before = svc.list.mock.calls.length;
      reconnected.next();
      expect(svc.list.mock.calls.length).toBe(before);
    });
  });
});
