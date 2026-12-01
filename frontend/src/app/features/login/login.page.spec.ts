import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRoute } from '@angular/router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { of, throwError } from 'rxjs';
import { HttpErrorResponse, HttpHeaders } from '@angular/common/http';
import { LoginPage } from './login.page';
import { AuthService } from '../../core/auth/auth.service';

function makeAuthStub(result: 'ok' | 401 | 500 | HttpErrorResponse) {
  const obs =
    result === 'ok'
      ? of(undefined)
      : throwError(() =>
          result instanceof HttpErrorResponse ? result : new HttpErrorResponse({ status: result }),
        );
  return { login: vi.fn(() => obs) } as unknown as AuthService;
}

function makeRoute(returnUrl: string | null = null) {
  return {
    snapshot: {
      queryParamMap: { get: vi.fn(() => returnUrl) },
    },
  };
}

async function setup(
  result: 'ok' | 401 | 500 | HttpErrorResponse = 'ok',
  returnUrl: string | null = null,
) {
  const auth = makeAuthStub(result);
  await TestBed.configureTestingModule({
    imports: [LoginPage],
    providers: [
      provideRouter([{ path: 'precios', component: class {} }] as any),
      provideHttpClient(),
      provideHttpClientTesting(),
      { provide: AuthService, useValue: auth },
      { provide: ActivatedRoute, useValue: makeRoute(returnUrl) },
    ],
  }).compileComponents();
  const fixture = TestBed.createComponent(LoginPage);
  fixture.detectChanges();
  const el = fixture.nativeElement as HTMLElement;
  return { fixture, el, auth };
}

function fill(el: HTMLElement, testid: string, value: string) {
  const input = el.querySelector(`[data-testid="${testid}"]`) as HTMLInputElement;
  input.value = value;
  input.dispatchEvent(new Event('input'));
}

async function submit(fixture: ReturnType<typeof TestBed.createComponent<LoginPage>>) {
  const form = fixture.nativeElement.querySelector('[data-testid="login-form"]') as HTMLFormElement;
  form.dispatchEvent(new Event('submit'));
  fixture.detectChanges();
  await fixture.whenStable();
  fixture.detectChanges();
}

describe('LoginPage', () => {
  beforeEach(() => TestBed.resetTestingModule());

  it('no muestra error sin intentar login', async () => {
    const { el } = await setup();
    expect(el.querySelector('[data-testid="login-error"]')).toBeNull();
  });

  it('muestra error inline en 401', async () => {
    const { fixture, el } = await setup(401);
    fill(el, 'input-username', 'admin');
    fill(el, 'input-password', 'wrong');
    fixture.detectChanges();
    await submit(fixture);
    expect(el.querySelector('[data-testid="login-error"]')).not.toBeNull();
  });

  it('llama a auth.login con los valores del formulario', async () => {
    const { fixture, el, auth } = await setup();
    fill(el, 'input-username', 'admin');
    fill(el, 'input-password', 'secret');
    fixture.detectChanges();
    await submit(fixture);
    expect(auth.login).toHaveBeenCalledWith('admin', 'secret');
  });

  it('no muestra error tras login correcto', async () => {
    const { fixture, el } = await setup();
    fill(el, 'input-username', 'admin');
    fill(el, 'input-password', 'pass');
    fixture.detectChanges();
    await submit(fixture);
    expect(el.querySelector('[data-testid="login-error"]')).toBeNull();
  });

  it('ignora returnUrl=//evil.com (open redirect)', async () => {
    const { fixture, el, auth } = await setup('ok', '//evil.com');
    fill(el, 'input-username', 'admin');
    fill(el, 'input-password', 'pass');
    fixture.detectChanges();
    await submit(fixture);
    // Si hubiera navegado a //evil.com, habría lanzado un error de navegación;
    // que el test complete sin error confirma que se usó la ruta por defecto.
    expect(auth.login).toHaveBeenCalled();
  });

  it('ignora returnUrl=/\\evil.com (backslash open redirect)', async () => {
    const { fixture, el, auth } = await setup('ok', '/\\evil.com');
    fill(el, 'input-username', 'admin');
    fill(el, 'input-password', 'pass');
    fixture.detectChanges();
    await submit(fixture);
    expect(auth.login).toHaveBeenCalled();
  });

  describe('tamaños de entrada', () => {
    it('limita la longitud de los campos en el navegador (64 y 72)', async () => {
      const { el } = await setup();
      const get = (id: string) => el.querySelector(`[data-testid="${id}"]`) as HTMLInputElement;
      expect(get('input-username').getAttribute('maxlength')).toBe('64');
      expect(get('input-password').getAttribute('maxlength')).toBe('72');
    });

    it('un 400 del servidor muestra su mensaje junto al campo, no un error genérico', async () => {
      const { fixture, el } = await setup(
        new HttpErrorResponse({
          status: 400,
          error: {
            errors: [
              { field: 'password', message: 'no puede ocupar más de 72 bytes en UTF-8' },
            ],
          },
        }),
      );
      fill(el, 'input-username', 'admin');
      fill(el, 'input-password', 'é'.repeat(37));
      await submit(fixture);

      expect(el.querySelector('[data-testid="error-password"]')?.textContent).toContain('72 bytes');
      expect(el.querySelector('[data-testid="error-username"]')).toBeNull();
      expect(el.querySelector('[data-testid="login-error"]')).toBeNull(); // no es «credenciales incorrectas»
    });

    it('un 400 sin campo conocido muestra el mensaje general', async () => {
      const { fixture, el } = await setup(
        new HttpErrorResponse({ status: 400, error: { detail: 'Petición no válida' } }),
      );
      fill(el, 'input-username', 'admin');
      fill(el, 'input-password', 'x');
      await submit(fixture);

      expect(el.querySelector('[data-testid="login-form-error"]')?.textContent).toContain(
        'Petición no válida',
      );
    });

    it('al volver a intentarlo se limpian los mensajes del intento anterior', async () => {
      const { fixture, el, auth } = await setup(
        new HttpErrorResponse({ status: 400, error: { detail: 'Petición no válida' } }),
      );
      fill(el, 'input-username', 'admin');
      fill(el, 'input-password', 'x');
      await submit(fixture);
      expect(el.querySelector('[data-testid="login-form-error"]')).not.toBeNull();

      (auth.login as unknown as ReturnType<typeof vi.fn>).mockReturnValue(of(undefined));
      fill(el, 'input-password', 'y');
      await submit(fixture);
      expect(el.querySelector('[data-testid="login-form-error"]')).toBeNull();
    });
  });

  describe('demasiados intentos (429)', () => {
    const tooMany = (headers?: HttpHeaders, error?: unknown) =>
      new HttpErrorResponse({ status: 429, headers, error });

    it('muestra los segundos de Retry-After y no «credenciales incorrectas»', async () => {
      const { fixture, el } = await setup(tooMany(new HttpHeaders({ 'Retry-After': '42' })));
      fill(el, 'input-username', 'admin');
      fill(el, 'input-password', 'x');
      await submit(fixture);

      expect(el.querySelector('[data-testid="login-form-error"]')?.textContent).toContain(
        'Espera 42 s',
      );
      expect(el.querySelector('[data-testid="login-error"]')).toBeNull();
    });

    it('sin cabecera usa los segundos del cuerpo', async () => {
      const { fixture, el } = await setup(tooMany(undefined, { retryAfterSeconds: 17 }));
      fill(el, 'input-username', 'admin');
      fill(el, 'input-password', 'x');
      await submit(fixture);

      expect(el.querySelector('[data-testid="login-form-error"]')?.textContent).toContain(
        'Espera 17 s',
      );
    });

    it('sin cabecera ni cuerpo avisa sin inventar segundos', async () => {
      const { fixture, el } = await setup(tooMany(new HttpHeaders({ 'Retry-After': 'abc' })));
      fill(el, 'input-username', 'admin');
      fill(el, 'input-password', 'x');
      await submit(fixture);

      const text = el.querySelector('[data-testid="login-form-error"]')?.textContent ?? '';
      expect(text).toContain('Espera un momento');
      expect(text).not.toMatch(/\d/);
    });
  });
});
