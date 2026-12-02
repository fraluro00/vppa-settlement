import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { signal } from '@angular/core';
import { Router } from '@angular/router';
import { Subject } from 'rxjs';
import { vi } from 'vitest';
import { App } from './app';
import { AuthService } from './core/auth/auth.service';
import { StreamEvent } from './core/sse/notification-events';
import {
  NotificationStreamService,
  StreamStatus,
} from './core/sse/notification-stream.service';
import { ToastService } from './core/toast/toast.service';

function makeAuthStub(authenticated: boolean, role: 'ADMIN' | 'VIEWER' = 'ADMIN') {
  return {
    isAuthenticated: Object.assign(signal(authenticated), { [Symbol.for('angular:signal')]: true }),
    username: Object.assign(signal(role.toLowerCase()), { [Symbol.for('angular:signal')]: true }),
    role: Object.assign(signal(role), { [Symbol.for('angular:signal')]: true }),
    isAdmin: Object.assign(signal(role === 'ADMIN'), { [Symbol.for('angular:signal')]: true }),
    sessionExpired: signal(false),
    logout: () => {},
  } as unknown as AuthService;
}

/** El stream real abriría una conexión: en estos tests se sustituye por un doble. */
function makeStreamStub() {
  return {
    connect: vi.fn(),
    disconnect: vi.fn(),
    events$: new Subject<StreamEvent>(),
    status: signal<StreamStatus>('closed'),
  };
}

describe('App', () => {
  it('crea la app', async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: makeAuthStub(false) },
        { provide: NotificationStreamService, useValue: makeStreamStub() },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(App);
    expect(fixture.componentInstance).toBeTruthy();
  });

  it('muestra la cabecera cuando el usuario está autenticado', async () => {
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: makeAuthStub(true) },
        { provide: NotificationStreamService, useValue: makeStreamStub() },
      ],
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
        { provide: NotificationStreamService, useValue: makeStreamStub() },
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
        { provide: NotificationStreamService, useValue: makeStreamStub() },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    const badge = (fixture.nativeElement as HTMLElement).querySelector('[data-testid="user-role"]');
    expect(badge?.classList.contains('role-badge--admin')).toBe(false);
  });

  describe('stream de avisos y caducidad de sesión', () => {
    async function setup(authenticated: boolean) {
      TestBed.resetTestingModule();
      const auth = makeAuthStub(authenticated);
      const stream = makeStreamStub();
      const toast = { info: vi.fn(), success: vi.fn(), error: vi.fn(), warning: vi.fn() };
      await TestBed.configureTestingModule({
        imports: [App],
        providers: [
          provideRouter([]),
          { provide: AuthService, useValue: auth },
          { provide: NotificationStreamService, useValue: stream },
          { provide: ToastService, useValue: { ...toast, toasts: signal([]), dismiss: vi.fn() } },
        ],
      }).compileComponents();
      const router = TestBed.inject(Router);
      const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
      const fixture = TestBed.createComponent(App);
      fixture.detectChanges();
      await fixture.whenStable();
      return { fixture, auth, stream, toast, navigate };
    }

    it('abre el stream mientras hay sesión', async () => {
      const { stream } = await setup(true);
      expect(stream.connect).toHaveBeenCalled();
      expect(stream.disconnect).not.toHaveBeenCalled();
    });

    it('no abre el stream sin sesión', async () => {
      const { stream } = await setup(false);
      expect(stream.connect).not.toHaveBeenCalled();
    });

    it('cierra el stream cuando la sesión termina', async () => {
      const { fixture, auth, stream } = await setup(true);
      (auth.isAuthenticated as unknown as ReturnType<typeof signal<boolean>>).set(false);
      fixture.detectChanges();
      await fixture.whenStable();
      expect(stream.disconnect).toHaveBeenCalled();
    });

    it('si la sesión caduca avisa y vuelve al login', async () => {
      const { fixture, auth, toast, navigate } = await setup(true);
      (auth.isAuthenticated as unknown as ReturnType<typeof signal<boolean>>).set(false);
      (auth.sessionExpired as unknown as ReturnType<typeof signal<boolean>>).set(true);
      fixture.detectChanges();
      await fixture.whenStable();

      expect(toast.info).toHaveBeenCalledWith('Tu sesión ha caducado. Inicia sesión de nuevo.');
      expect(navigate).toHaveBeenCalledWith(['/login']);
    });

    it('si la sesión no ha caducado no se muestra el aviso de caducidad', async () => {
      const { toast, navigate } = await setup(true);
      expect(toast.info).not.toHaveBeenCalled();
      expect(navigate).not.toHaveBeenCalled();
    });
  });

  describe('indicador de conexión en vivo', () => {
    async function setup(status: StreamStatus) {
      TestBed.resetTestingModule();
      const stream = makeStreamStub();
      stream.status.set(status);
      await TestBed.configureTestingModule({
        imports: [App],
        providers: [
          provideRouter([]),
          { provide: AuthService, useValue: makeAuthStub(true) },
          { provide: NotificationStreamService, useValue: stream },
        ],
      }).compileComponents();
      const fixture = TestBed.createComponent(App);
      fixture.detectChanges();
      await fixture.whenStable();
      const el = fixture.nativeElement as HTMLElement;
      const indicator = () => el.querySelector('[data-testid="live-status"]') as HTMLElement;
      const refresh = async () => {
        fixture.detectChanges();
        await fixture.whenStable();
      };
      return { fixture, stream, indicator, refresh };
    }

    it('abierto: punto verde y «En vivo»', async () => {
      const { indicator } = await setup('open');
      expect(indicator().textContent?.trim()).toBe('En vivo');
      expect(indicator().getAttribute('data-status')).toBe('open');
      expect(indicator().querySelector('.live-dot')).not.toBeNull();
    });

    it('reconectando: punto ámbar y «Reconectando…»', async () => {
      const { indicator } = await setup('reconnecting');
      expect(indicator().textContent?.trim()).toBe('Reconectando…');
      expect(indicator().getAttribute('data-status')).toBe('reconnecting');
      expect(indicator().querySelector('.live-dot')).not.toBeNull();
    });

    it('cerrado: no muestra nada', async () => {
      const { indicator } = await setup('closed');
      expect(indicator().textContent?.trim()).toBe('');
      expect(indicator().querySelector('.live-dot')).toBeNull();
      expect(indicator().getAttribute('data-status')).toBe('closed');
    });

    it('conectando por primera vez: «Conectando…», no «Reconectando…»', async () => {
      const { indicator } = await setup('connecting');
      expect(indicator().textContent?.trim()).toBe('Conectando…');
    });

    it('abierto en otra pestaña: «Abierto en otra pestaña» y el botón «Reconectar aquí»', async () => {
      const { indicator, fixture } = await setup('replaced');
      const button = fixture.nativeElement.querySelector(
        '[data-testid="btn-live-reconnect"]',
      ) as HTMLButtonElement;

      expect(indicator().textContent?.trim()).toBe('Abierto en otra pestaña');
      expect(indicator().getAttribute('data-status')).toBe('replaced');
      expect(button.textContent?.trim()).toBe('Reconectar aquí');
    });

    it('«Reconectar aquí» vuelve a conectar el stream en esta pestaña', async () => {
      const { fixture, stream } = await setup('replaced');
      stream.connect.mockClear(); // la conexión inicial de la sesión no cuenta

      (
        fixture.nativeElement.querySelector('[data-testid="btn-live-reconnect"]') as HTMLButtonElement
      ).click();

      expect(stream.connect).toHaveBeenCalledTimes(1);
    });

    it('el botón solo aparece en replaced y desaparece al recuperar el stream', async () => {
      const { fixture, stream, refresh } = await setup('open');
      const button = () => fixture.nativeElement.querySelector('[data-testid="btn-live-reconnect"]');
      expect(button()).toBeNull();

      stream.status.set('replaced');
      await refresh();
      expect(button()).not.toBeNull();

      stream.status.set('open');
      await refresh();
      expect(button()).toBeNull();

      for (const status of ['connecting', 'reconnecting', 'closed'] as const) {
        stream.status.set(status);
        await refresh();
        expect(button()).toBeNull();
      }
    });

    it('es una región aria-live polite', async () => {
      const { indicator } = await setup('open');
      expect(indicator().getAttribute('aria-live')).toBe('polite');
    });

    it('la región es la misma al cambiar de estado, para que el cambio se anuncie', async () => {
      const { indicator, stream, refresh } = await setup('open');
      const region = indicator();
      expect(indicator().textContent?.trim()).toBe('En vivo');

      stream.status.set('reconnecting');
      await refresh();
      expect(indicator()).toBe(region);
      expect(indicator().textContent?.trim()).toBe('Reconectando…');

      stream.status.set('open');
      await refresh();
      expect(indicator()).toBe(region);
      expect(indicator().textContent?.trim()).toBe('En vivo');

      stream.status.set('closed');
      await refresh();
      expect(indicator()).toBe(region);
      expect(indicator().textContent?.trim()).toBe('');
    });

    it('el texto sigue en el DOM aunque en estrecho solo se vea el punto', async () => {
      const { indicator } = await setup('open');
      expect(indicator().querySelector('.live-text')?.textContent?.trim()).toBe('En vivo');
      expect(indicator().querySelector('.live-dot')?.getAttribute('aria-hidden')).toBe('true');
    });
  });
});
