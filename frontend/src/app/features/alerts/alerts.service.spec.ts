import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { API_URL } from '../../core/api/api.config';
import { AlertsService } from './alerts.service';

describe('AlertsService', () => {
  let svc: AlertsService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    svc = TestBed.inject(AlertsService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('list emite GET con page y size', () => {
    svc.list(1, 100).subscribe();
    const req = http.expectOne(`${API_URL}/alerts?page=1&size=100`);
    expect(req.request.method).toBe('GET');
    req.flush({ content: [], page: 1, size: 100, totalElements: 0, totalPages: 0 });
  });

  it('create emite POST con el umbral y la dirección', () => {
    svc.create({ thresholdEurMwh: -0.25, direction: 'BELOW' }).subscribe();
    const req = http.expectOne(`${API_URL}/alerts`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ thresholdEurMwh: -0.25, direction: 'BELOW' });
    req.flush({});
  });

  it('delete emite DELETE sobre el id', () => {
    svc.delete('a1').subscribe();
    const req = http.expectOne(`${API_URL}/alerts/a1`);
    expect(req.request.method).toBe('DELETE');
    req.flush(null, { status: 204, statusText: 'No Content' });
  });

  it('notifications emite GET a /alerts/notifications con page y size', () => {
    svc.notifications(2, 20).subscribe();
    const req = http.expectOne(`${API_URL}/alerts/notifications?page=2&size=20`);
    expect(req.request.method).toBe('GET');
    req.flush({ content: [], page: 2, size: 20, totalElements: 0, totalPages: 0 });
  });

  it('propaga el 404 de un borrado sin transformarlo', () => {
    let error: HttpErrorResponse | undefined;
    svc.delete('a1').subscribe({ error: (e: HttpErrorResponse) => (error = e) });
    http
      .expectOne(`${API_URL}/alerts/a1`)
      .flush({ detail: 'No existe' }, { status: 404, statusText: 'Not Found' });
    expect(error?.status).toBe(404);
  });
});
