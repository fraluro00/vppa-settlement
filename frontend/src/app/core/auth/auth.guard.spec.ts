import { TestBed } from '@angular/core/testing';
import {
  ActivatedRouteSnapshot,
  CanActivateFn,
  provideRouter,
  RouterStateSnapshot,
} from '@angular/router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { adminGuard, authGuard, guestGuard } from './auth.guard';
import { AuthService } from './auth.service';

function makeAuth(isAuthenticated: boolean, isAdmin = false): unknown {
  return {
    isAuthenticated: Object.assign(() => isAuthenticated, { [Symbol.for('angular:signal')]: true }),
    isAdmin: Object.assign(() => isAdmin, { [Symbol.for('angular:signal')]: true }),
  };
}

const dummyCmp = class {};
const stubRoutes = [
  { path: 'login', component: dummyCmp },
  { path: 'precios', component: dummyCmp },
  { path: '', component: dummyCmp },
] as any;

function runGuard(guard: CanActivateFn, auth: unknown) {
  TestBed.configureTestingModule({
    providers: [provideRouter(stubRoutes), { provide: AuthService, useValue: auth }],
  });
  const route = {} as ActivatedRouteSnapshot;
  const state = { url: '/protected' } as RouterStateSnapshot;
  return TestBed.runInInjectionContext(() => guard(route, state));
}

describe('authGuard', () => {
  beforeEach(() => TestBed.resetTestingModule());

  it('permite si isAuthenticated', () => {
    expect(runGuard(authGuard, makeAuth(true))).toBe(true);
  });

  it('redirige a /login con returnUrl si no autenticado', () => {
    const result = runGuard(authGuard, makeAuth(false)) as any;
    expect(result.toString()).toContain('login');
    expect(result.queryParams['returnUrl']).toBe('/protected');
  });
});

describe('adminGuard', () => {
  beforeEach(() => TestBed.resetTestingModule());

  it('permite si isAdmin', () => {
    expect(runGuard(adminGuard, makeAuth(true, true))).toBe(true);
  });

  it('redirige a / para VIEWER', () => {
    const result = runGuard(adminGuard, makeAuth(true, false)) as any;
    expect(result.toString()).toBe('/');
  });
});

describe('guestGuard', () => {
  beforeEach(() => TestBed.resetTestingModule());

  it('permite si NO autenticado', () => {
    expect(runGuard(guestGuard, makeAuth(false))).toBe(true);
  });

  it('redirige a /precios si ya autenticado', () => {
    const result = runGuard(guestGuard, makeAuth(true)) as any;
    expect(result.toString()).toContain('precios');
  });
});
