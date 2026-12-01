import { ApplicationInitStatus } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Subject } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastService } from '../toast/toast.service';
import { AlertTriggeredEvent, SettlementEvent, StreamEvent } from './notification-events';
import {
  GROUP_WINDOW_MS,
  LiveNotificationsService,
  provideLiveNotifications,
} from './live-notifications.service';
import { NotificationStreamService } from './notification-stream.service';

const alert = (peakPrice: number, direction: 'ABOVE' | 'BELOW' = 'ABOVE'): StreamEvent => ({
  type: 'alert.triggered',
  payload: {
    alertId: `a${peakPrice}`,
    direction,
    thresholdEurMwh: 100,
    triggeredHours: 2,
    firstHour: '2025-01-15T10:00:00+01:00',
    peakPrice,
  } satisfies AlertTriggeredEvent,
});

const settlement = (n = 1): StreamEvent => ({
  type: 'settlement',
  payload: {
    settlementId: `s${n}`,
    contractId: `c${n}`,
    period: '2025-01',
    amountEur: 10,
    totalEnergyMwh: 2,
    hoursSettled: 744,
    expectedHours: 744,
  } satisfies SettlementEvent,
});

describe('LiveNotificationsService', () => {
  let events: Subject<StreamEvent>;
  let toast: { warning: ReturnType<typeof vi.fn>; info: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    vi.useFakeTimers();
    events = new Subject<StreamEvent>();
    toast = { warning: vi.fn(), info: vi.fn() };
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        { provide: NotificationStreamService, useValue: { events$: events.asObservable() } },
        { provide: ToastService, useValue: toast },
      ],
    });
    TestBed.inject(LiveNotificationsService);
  });

  afterEach(() => {
    TestBed.resetTestingModule();
    vi.useRealTimers();
  });

  it('junta las alertas que llegan en la ventana en un solo toast con el pico', () => {
    events.next(alert(150.1));
    events.next(alert(282.34));
    vi.advanceTimersByTime(300);
    events.next(alert(200));
    expect(toast.warning).not.toHaveBeenCalled();

    vi.advanceTimersByTime(GROUP_WINDOW_MS);

    expect(toast.warning).toHaveBeenCalledTimes(1);
    expect(toast.warning).toHaveBeenCalledWith('3 alertas disparadas · pico 282,34 €/MWh');
  });

  it('una sola alerta usa el singular', () => {
    events.next(alert(1234.5));
    vi.advanceTimersByTime(GROUP_WINDOW_MS);
    expect(toast.warning).toHaveBeenCalledWith('1 alerta disparada · pico 1.234,50 €/MWh');
  });

  it('el toast sale al cumplirse la ventana desde la primera alerta, no antes', () => {
    events.next(alert(100));
    vi.advanceTimersByTime(GROUP_WINDOW_MS - 1);
    expect(toast.warning).not.toHaveBeenCalled();
    vi.advanceTimersByTime(1);
    expect(toast.warning).toHaveBeenCalledTimes(1);
  });

  it('las ráfagas separadas generan toasts separados', () => {
    events.next(alert(100));
    vi.advanceTimersByTime(GROUP_WINDOW_MS);
    events.next(alert(200));
    events.next(alert(210));
    vi.advanceTimersByTime(GROUP_WINDOW_MS);

    expect(toast.warning).toHaveBeenNthCalledWith(1, '1 alerta disparada · pico 100,00 €/MWh');
    expect(toast.warning).toHaveBeenNthCalledWith(2, '2 alertas disparadas · pico 210,00 €/MWh');
  });

  it('las alertas por debajo muestran el mínimo y no se mezclan con el pico', () => {
    events.next(alert(-3, 'BELOW'));
    events.next(alert(10, 'BELOW'));
    vi.advanceTimersByTime(GROUP_WINDOW_MS);
    expect(toast.warning).toHaveBeenCalledWith('2 alertas disparadas · mínimo -3,00 €/MWh');
  });

  it('si hay de ambas direcciones muestra pico y mínimo', () => {
    events.next(alert(282.34, 'ABOVE'));
    events.next(alert(-3, 'BELOW'));
    vi.advanceTimersByTime(GROUP_WINDOW_MS);
    expect(toast.warning).toHaveBeenCalledWith(
      '2 alertas disparadas · pico 282,34 €/MWh · mínimo -3,00 €/MWh',
    );
  });

  it('agrupa las liquidaciones en un toast informativo', () => {
    events.next(settlement(1));
    events.next(settlement(2));
    events.next(settlement(3));
    vi.advanceTimersByTime(GROUP_WINDOW_MS);

    expect(toast.info).toHaveBeenCalledTimes(1);
    expect(toast.info).toHaveBeenCalledWith('3 contratos liquidados');
  });

  it('una liquidación usa el singular', () => {
    events.next(settlement());
    vi.advanceTimersByTime(GROUP_WINDOW_MS);
    expect(toast.info).toHaveBeenCalledWith('1 contrato liquidado');
  });

  it('alertas y liquidaciones se agrupan por separado', () => {
    events.next(alert(100));
    events.next(settlement());
    events.next(alert(120));
    vi.advanceTimersByTime(GROUP_WINDOW_MS);

    expect(toast.warning).toHaveBeenCalledWith('2 alertas disparadas · pico 120,00 €/MWh');
    expect(toast.info).toHaveBeenCalledWith('1 contrato liquidado');
  });

  it('al destruirse no muestra toasts pendientes', () => {
    events.next(alert(100));
    TestBed.resetTestingModule();
    vi.advanceTimersByTime(GROUP_WINDOW_MS * 2);
    expect(toast.warning).not.toHaveBeenCalled();
  });
});

describe('provideLiveNotifications', () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => {
    TestBed.resetTestingModule();
    vi.useRealTimers();
  });

  it('arranca el servicio al iniciar la app, sin que nadie lo inyecte', async () => {
    const events = new Subject<StreamEvent>();
    const toast = { warning: vi.fn(), info: vi.fn() };
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        provideLiveNotifications(),
        { provide: NotificationStreamService, useValue: { events$: events.asObservable() } },
        { provide: ToastService, useValue: toast },
      ],
    });
    await TestBed.inject(ApplicationInitStatus).donePromise;

    events.next(alert(282.34));
    vi.advanceTimersByTime(GROUP_WINDOW_MS);

    expect(toast.warning).toHaveBeenCalledWith('1 alerta disparada · pico 282,34 €/MWh');
  });

  it('sin el proveedor no se muestra ningún toast (comprueba que el test mide algo)', async () => {
    const events = new Subject<StreamEvent>();
    const toast = { warning: vi.fn(), info: vi.fn() };
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        { provide: NotificationStreamService, useValue: { events$: events.asObservable() } },
        { provide: ToastService, useValue: toast },
      ],
    });
    await TestBed.inject(ApplicationInitStatus).donePromise;

    events.next(alert(282.34));
    vi.advanceTimersByTime(GROUP_WINDOW_MS);

    expect(toast.warning).not.toHaveBeenCalled();
  });
});
