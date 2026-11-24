import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { signal } from '@angular/core';
import { App } from './app';
import { AuthService } from './core/auth/auth.service';

function makeAuthStub(authenticated: boolean, role: 'ADMIN' | 'VIEWER' = 'ADMIN') {
  return {
    isAuthenticated: Object.assign(signal(authenticated), { [Symbol.for('angular:signal')]: true }),
    username: Object.assign(signal(role.toLowerCase()), { [Symbol.for('angular:signal')]: true }),
    role: Object.assign(signal(role), { [Symbol.for('angular:signal')]: true }),
    isAdmin: Object.assign(signal(role === 'ADMIN'), { [Symbol.for('angular:signal')]: true }),
    logout: () => {},
  } as unknown as AuthService;
}

describe('App', () => {
  it('crea la app', async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([]), { provide: AuthService, useValue: makeAuthStub(false) }],
    }).compileComponents();
    const fixture = TestBed.createComponent(App);
    expect(fixture.componentInstance).toBeTruthy();
  });

  it('muestra la cabecera cuando el usuario está autenticado', async () => {
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([]), { provide: AuthService, useValue: makeAuthStub(true) }],
    }).compileComponents();
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('.brand')?.textContent).toContain('PPA Settlement');
  });

  it('marca el badge como admin cuando el rol es ADMIN', async () => {
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: makeAuthStub(true, 'ADMIN') },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    const badge = (fixture.nativeElement as HTMLElement).querySelector('[data-testid="user-role"]');
    expect(badge?.classList.contains('role-badge--admin')).toBe(true);
  });

  it('no marca el badge como admin cuando el rol es VIEWER', async () => {
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: makeAuthStub(true, 'VIEWER') },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    const badge = (fixture.nativeElement as HTMLElement).querySelector('[data-testid="user-role"]');
    expect(badge?.classList.contains('role-badge--admin')).toBe(false);
  });
});
