import { ApplicationInitStatus } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Subject } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { appConfig } from './app.config';
import { GROUP_WINDOW_MS } from './core/sse/live-notifications.service';
import { StreamEvent } from './core/sse/notification-events';
import { NotificationStreamService } from './core/sse/notification-stream.service';
import { ToastService } from './core/toast/toast.service';

describe('appConfig', () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => {
    TestBed.resetTestingModule();
    vi.useRealTimers();
  });

  it('arranca los avisos en vivo: un evento del stream acaba en un toast', async () => {
    const events = new Subject<StreamEvent>();
    const toast = { warning: vi.fn(), info: vi.fn() };
    TestBed.configureTestingModule({
      providers: [
        ...appConfig.providers,
        { provide: NotificationStreamService, useValue: { events$: events.asObservable() } },
        { provide: ToastService, useValue: toast },
      ],
    });
    await TestBed.inject(ApplicationInitStatus).donePromise;

    events.next({
      type: 'settlement',
      payload: {
        settlementId: 's1',
        contractId: 'c1',
        period: '2025-01',
        amountEur: 1,
        totalEnergyMwh: 1,
        hoursSettled: 744,
        expectedHours: 744,
      },
    });
    vi.advanceTimersByTime(GROUP_WINDOW_MS);

    expect(toast.info).toHaveBeenCalledWith('1 contrato liquidado');
  });
});
