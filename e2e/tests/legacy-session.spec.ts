import { APIRequestContext, Page, expect, test } from '@playwright/test';
import { LoginPage } from '../pages/login.page';
import { PricesPage } from '../pages/prices.page';
import { ADMIN, API, HEALTH, JWT_ISSUER, JWT_SECRET, backendIsUp } from '../support/api';
import { appToken } from '../support/jwt';

/**
 * Al exigir el emisor (iss) en los JWT, las sesiones abiertas antes del cambio (tokens sin iss) dejan de
 * valer: la app debe avisar, volver al login y permitir entrar de nuevo. Los tokens se firman con el
 * secreto de desarrollo (E2E_JWT_SECRET / E2E_JWT_ISSUER si el backend usa otros).
 */
const legacyToken = () => appToken(JWT_SECRET, { sub: 'admin', role: 'ADMIN' });
const currentToken = () => appToken(JWT_SECRET, { sub: 'admin', role: 'ADMIN', issuer: JWT_ISSUER });

let backendUp = false;
let backendUsesDevSecret = false;

const apiStatus = (request: APIRequestContext, token: string) =>
  request.get(`${API}/alerts?size=1`, { headers: { Authorization: `Bearer ${token}` } }).then((r) => r.status());

/** Deja una sesión «abierta» en el navegador antes de que cargue la aplicación. */
async function seedSession(page: Page, token: string) {
  await page.addInitScript(
    ([t, expiresAt]) =>
      sessionStorage.setItem(
        'auth',
        JSON.stringify({ token: t, username: 'admin', role: 'ADMIN', expiresAt }),
      ),
    [token, Date.now() + 3_600_000] as const,
  );
}

test.beforeAll(async ({ request }) => {
  backendUp = await backendIsUp(request);
  // Si el backend usa otro secreto, ni siquiera el token «bueno» se acepta y la prueba no demostraría nada.
  backendUsesDevSecret = backendUp && (await apiStatus(request, currentToken())) === 200;
});

test.describe('sesiones con un token antiguo', () => {
  test.skip(!!process.env.BASE_URL, 'Firma tokens con el secreto de desarrollo del backend local');

  test.beforeEach(() => {
    test.skip(!backendUp, `Backend no disponible en ${HEALTH}: arranca el stack local (ver README)`);
    test.skip(
      !backendUsesDevSecret,
      'El backend no acepta un token firmado con E2E_JWT_SECRET y E2E_JWT_ISSUER: no se puede fabricar la sesión',
    );
  });

  test('un token con el emisor correcto mantiene la sesión', async ({ page }) => {
    await seedSession(page, currentToken());
    await page.goto('/precios');
    await new PricesPage(page).expectLoaded();
  });

  test('un token sin emisor (de antes del cambio) cierra la sesión y se puede entrar de nuevo', async ({
    page,
    request,
  }) => {
    // El servidor ya no lo acepta: es lo que le pasaría a una sesión abierta antes de desplegar.
    expect(await apiStatus(request, legacyToken())).toBe(401);

    await seedSession(page, legacyToken());
    await page.goto('/precios');

    await expect(page).toHaveURL(/\/login/);
    await expect(page.getByTestId('toast-item')).toContainText('Tu sesión ha caducado');

    // Entrar de nuevo con usuario y contraseña emite un token con iss y vuelve a funcionar.
    await new LoginPage(page).login(ADMIN.user, ADMIN.pass);
    await new PricesPage(page).expectLoaded();
    expect(await page.evaluate(() => JSON.parse(sessionStorage.getItem('auth') ?? '{}').token))
      .not.toBe(legacyToken());
  });

  test('un token de otro emisor tampoco vale', async ({ request }) => {
    const other = appToken(JWT_SECRET, { sub: 'admin', role: 'ADMIN', issuer: 'otra-aplicacion' });
    expect(await apiStatus(request, other)).toBe(401);
  });
});
