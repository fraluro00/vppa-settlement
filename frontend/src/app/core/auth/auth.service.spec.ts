import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient } from '@angular/common/http';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthService } from './auth.service';
import { API_URL } from '../api/api.config';

describe('AuthService', () => {
  let service: AuthService;
  let http: HttpTestingController;

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    sessionStorage.clear();
    vi.useRealTimers();
  });

  it('no autenticado por defecto', () => {
    expect(service.isAuthenticated()).toBe(false);
  });

  it('login guarda token, username y role', () => {
    service.login('admin', 'secret').subscribe();
    http.expectOne(`${API_URL}/auth/login`).flush({
      token: 'tok',
      role: 'ADMIN',
      expiresIn: 3600,
    });

    expect(service.token()).toBe('tok');
    expect(service.username()).toBe('admin');
    expect(service.role()).toBe('ADMIN');
    expect(service.isAdmin()).toBe(true);
    expect(service.isAuthenticated()).toBe(true);
    expect(sessionStorage.getItem('auth')).toContain('tok');
  });

  it('guarda el nombre canónico del servidor aunque se escriba con otra grafía', () => {
    service.login('ADMIN', 'secret').subscribe();
    http
      .expectOne(`${API_URL}/auth/login`)
      .flush({ token: 'tok', role: 'ADMIN', username: 'admin', expiresIn: 3600 });

    expect(service.username()).toBe('admin');
  });

  it('si el servidor no envía el nombre usa el escrito', () => {
    service.login('admin', 'secret').subscribe();
    http.expectOne(`${API_URL}/auth/login`).flush({ token: 'tok', role: 'ADMIN', expiresIn: 3600 });

    expect(service.username()).toBe('admin');
  });

  it('logout limpia signal y sessionStorage', () => {
    service.login('admin', 'secret').subscribe();
    http.expectOne(`${API_URL}/auth/login`).flush({ token: 'tok', role: 'ADMIN', expiresIn: 3600 });

    service.logout();

    expect(service.isAuthenticated()).toBe(false);
    expect(service.token()).toBeNull();
    expect(sessionStorage.getItem('auth')).toBeNull();
  });

  it('restaura sesión válida de sessionStorage', () => {
    sessionStorage.setItem(
      'auth',
      JSON.stringify({
        token: 'stored',
        username: 'viewer',
        role: 'VIEWER',
        expiresAt: Date.now() + 60_000,
      }),
    );
    // Crear un contexto nuevo para que el constructor llame restoreSession() con datos en storage
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    const fresh = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);

    expect(fresh.isAuthenticated()).toBe(true);
    expect(fresh.token()).toBe('stored');
  });

  it('descarta sesión expirada de sessionStorage', () => {
    sessionStorage.setItem(
      'auth',
      JSON.stringify({
        token: 'old',
        username: 'viewer',
        role: 'VIEWER',
        expiresAt: Date.now() - 1,
      }),
    );
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    const fresh = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);

    expect(fresh.isAuthenticated()).toBe(false);
    expect(sessionStorage.getItem('auth')).toBeNull();
  });

  it('programa logout automático al expirar el token', () => {
    vi.useFakeTimers();
    service.login('admin', 'secret').subscribe();
    http.expectOne(`${API_URL}/auth/login`).flush({ token: 'tok', role: 'ADMIN', expiresIn: 10 });

    expect(service.isAuthenticated()).toBe(true);
    vi.advanceTimersByTime(11_000);
    expect(service.isAuthenticated()).toBe(false);
    expect(sessionStorage.getItem('auth')).toBeNull();
  });

  it('al caducar el token marca la sesión como caducada', () => {
    vi.useFakeTimers();
    service.login('admin', 'secret').subscribe();
    http.expectOne(`${API_URL}/auth/login`).flush({ token: 'tok', role: 'ADMIN', expiresIn: 10 });
    expect(service.sessionExpired()).toBe(false);

    vi.advanceTimersByTime(11_000);

    expect(service.sessionExpired()).toBe(true);
  });

  it('cerrar sesión a mano no la marca como caducada', () => {
    service.login('admin', 'secret').subscribe();
    http.expectOne(`${API_URL}/auth/login`).flush({ token: 'tok', role: 'ADMIN', expiresIn: 3600 });
    service.logout();
    expect(service.sessionExpired()).toBe(false);
  });

  it('expireSession() cierra la sesión y la marca como caducada', () => {
    service.login('admin', 'secret').subscribe();
    http.expectOne(`${API_URL}/auth/login`).flush({ token: 'tok', role: 'ADMIN', expiresIn: 3600 });

    service.expireSession();

    expect(service.isAuthenticated()).toBe(false);
    expect(service.sessionExpired()).toBe(true);
    expect(sessionStorage.getItem('auth')).toBeNull();
  });

  it('un nuevo login limpia la marca de caducada', () => {
    service.expireSession();
    service.login('admin', 'secret').subscribe();
    http.expectOne(`${API_URL}/auth/login`).flush({ token: 'tok', role: 'ADMIN', expiresIn: 3600 });
    expect(service.sessionExpired()).toBe(false);
  });
});
