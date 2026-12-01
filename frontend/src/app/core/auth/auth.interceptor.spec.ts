import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { Router, provideRouter } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { authInterceptor } from './auth.interceptor';
import { AuthService } from './auth.service';
import { ToastService } from '../toast/toast.service';
import { API_URL } from '../api/api.config';

function makeAuthStub(token: string | null = 'my-token') {
  return {
    token: signal(token),
    logout: vi.fn(),
    expireSession: vi.fn(),
    isAuthenticated: signal(true),
  } as unknown as AuthService;
}

describe('authInterceptor', () => {
  let http: HttpClient;
  let httpMock: HttpTestingController;
  let auth: AuthService;
  let toast: {
    error: ReturnType<typeof vi.fn>;
    success: ReturnType<typeof vi.fn>;
    info: ReturnType<typeof vi.fn>;
  };

  beforeEach(() => {
    auth = makeAuthStub();
    toast = { error: vi.fn(), success: vi.fn(), info: vi.fn() };

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        provideRouter([{ path: 'login', component: class {} }] as any),
        { provide: AuthService, useValue: auth },
        { provide: ToastService, useValue: toast },
      ],
    });
    http = TestBed.inject(HttpClient);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('añade Authorization a requests a la API', () => {
    http.get(`${API_URL}/contracts`).subscribe();
    const req = httpMock.expectOne(`${API_URL}/contracts`);
    expect(req.request.headers.get('Authorization')).toBe('Bearer my-token');
    req.flush([]);
  });

  it('NO añade cabecera a URLs externas', () => {
    http.get('https://external.example.com/data').subscribe();
    const req = httpMock.expectOne('https://external.example.com/data');
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush({});
  });

  it('401 en /auth/login NO caduca la sesión', () => {
    http.post(`${API_URL}/auth/login`, {}).subscribe({ error: () => {} });
    httpMock
      .expectOne(`${API_URL}/auth/login`)
      .flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(auth.expireSession).not.toHaveBeenCalled();
    expect(auth.logout).not.toHaveBeenCalled();
  });

  it('401 en otra ruta caduca la sesión y deja la navegación a App', () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate');
    http.get(`${API_URL}/contracts`).subscribe({ error: () => {} });
    httpMock
      .expectOne(`${API_URL}/contracts`)
      .flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(auth.expireSession).toHaveBeenCalledTimes(1);
    expect(auth.logout).not.toHaveBeenCalled();
    expect(navigate).not.toHaveBeenCalled();
  });

  it('403 muestra toast de error sin cerrar sesión', () => {
    http.get(`${API_URL}/settlements`).subscribe({ error: () => {} });
    httpMock
      .expectOne(`${API_URL}/settlements`)
      .flush({ detail: 'Sin permisos' }, { status: 403, statusText: 'Forbidden' });
    expect(toast.error).toHaveBeenCalledWith('Sin permisos');
    expect(auth.logout).not.toHaveBeenCalled();
    expect(auth.expireSession).not.toHaveBeenCalled();
  });

  it('500 muestra toast de error', () => {
    http.get(`${API_URL}/prices`).subscribe({ error: () => {} });
    httpMock
      .expectOne(`${API_URL}/prices`)
      .flush({ detail: 'Error interno' }, { status: 500, statusText: 'Internal Server Error' });
    expect(toast.error).toHaveBeenCalledWith('Error interno');
  });

  it('status 0 muestra toast sin conexión', () => {
    http.get(`${API_URL}/prices`).subscribe({ error: () => {} });
    httpMock.expectOne(`${API_URL}/prices`).error(new ProgressEvent('error'));
    expect(toast.error).toHaveBeenCalledWith('Sin conexión con el servidor');
  });

  it('400 NO muestra toast', () => {
    http.get(`${API_URL}/prices`).subscribe({ error: () => {} });
    httpMock.expectOne(`${API_URL}/prices`).flush({}, { status: 400, statusText: 'Bad Request' });
    expect(toast.error).not.toHaveBeenCalled();
  });
});
