import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { API_URL } from '../../core/api/api.config';
import { ContractsService } from './contracts.service';
import { ContractPayload } from './contracts.types';

const PAYLOAD: ContractPayload = {
  counterparty: 'Acme',
  type: 'VIRTUAL',
  technology: 'SOLAR',
  fixedPriceEurMwh: 50,
  capacityMw: 10,
  startDate: '2026-01-01',
  endDate: null,
};

describe('ContractsService', () => {
  let svc: ContractsService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    svc = TestBed.inject(ContractsService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('list emite GET con page y size', () => {
    svc.list(0, 20).subscribe();
    const req = http.expectOne(`${API_URL}/contracts?page=0&size=20`);
    expect(req.request.method).toBe('GET');
    req.flush({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
  });

  it('create emite POST con el payload', () => {
    svc.create(PAYLOAD).subscribe();
    const req = http.expectOne(`${API_URL}/contracts`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toMatchObject({ counterparty: 'Acme' });
    req.flush({ id: '1', ...PAYLOAD });
  });

  it('update emite PUT con el id correcto', () => {
    svc.update('abc-123', PAYLOAD).subscribe();
    const req = http.expectOne(`${API_URL}/contracts/abc-123`);
    expect(req.request.method).toBe('PUT');
    req.flush({ id: 'abc-123', ...PAYLOAD });
  });

  it('propaga un 400 con errors[] al suscriptor con la forma esperada', () => {
    let caught: HttpErrorResponse | undefined;
    svc.create(PAYLOAD).subscribe({ error: (e: HttpErrorResponse) => (caught = e) });
    const req = http.expectOne(`${API_URL}/contracts`);
    req.flush(
      {
        detail: 'Invalid request content.',
        errors: [{ field: 'capacityMw', message: 'Debe ser positivo' }],
      },
      { status: 400, statusText: 'Bad Request' },
    );
    expect(caught).toBeInstanceOf(HttpErrorResponse);
    expect(caught!.status).toBe(400);
    expect(caught!.error.errors).toEqual([{ field: 'capacityMw', message: 'Debe ser positivo' }]);
  });
});
