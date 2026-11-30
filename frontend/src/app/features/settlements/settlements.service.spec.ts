import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { API_URL } from '../../core/api/api.config';
import { SettlementsService } from './settlements.service';

describe('SettlementsService', () => {
  let svc: SettlementsService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    svc = TestBed.inject(SettlementsService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('list emite GET con contractId, page y size', () => {
    svc.list('c1', 2, 20).subscribe();
    const req = http.expectOne(`${API_URL}/settlements?contractId=c1&page=2&size=20`);
    expect(req.request.method).toBe('GET');
    req.flush({ content: [], page: 2, size: 20, totalElements: 0, totalPages: 0 });
  });

  it('run emite POST con el periodo como query param', () => {
    svc.run('2026-10').subscribe();
    const req = http.expectOne(`${API_URL}/settlements/run?period=2026-10`);
    expect(req.request.method).toBe('POST');
    req.flush({ period: '2026-10', settled: [], skipped: [] });
  });

  it('run propaga el 409 sin transformarlo', () => {
    let error: HttpErrorResponse | undefined;
    svc.run('2026-10').subscribe({ error: (e: HttpErrorResponse) => (error = e) });
    http
      .expectOne(`${API_URL}/settlements/run?period=2026-10`)
      .flush({ detail: 'Sin precios' }, { status: 409, statusText: 'Conflict' });
    expect(error?.status).toBe(409);
  });
});
