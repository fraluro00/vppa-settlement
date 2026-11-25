import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { API_URL } from '../../core/api/api.config';
import { PricesService } from './prices.service';

describe('PricesService', () => {
  let svc: PricesService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    svc = TestBed.inject(PricesService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('getPrices emite GET con los query params correctos', () => {
    svc.getPrices('2026-11-01', '2026-11-07').subscribe();
    const req = http.expectOne(`${API_URL}/prices?from=2026-11-01&to=2026-11-07`);
    expect(req.request.method).toBe('GET');
    req.flush([]);
  });

  it('ingest emite POST con query param date', () => {
    svc.ingest('2026-11-20').subscribe();
    const req = http.expectOne(`${API_URL}/prices/ingest?date=2026-11-20`);
    expect(req.request.method).toBe('POST');
    req.flush({ date: '2026-11-20', hours: 24 });
  });
});
