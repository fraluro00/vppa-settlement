import { APIRequestContext, Page, Request, expect, test } from '@playwright/test';
import { AlertsPage } from '../pages/alerts.page';
import { LoginPage } from '../pages/login.page';

/**
 * Aviso de alerta en vivo por SSE. Necesita el stack local (docker compose + backend + frontend) con el
 * backend apuntando al stub de REE: APP_REE_BASE_URL=http://localhost:9099 (ver README, «Stub de REE»).
 */
const API = process.env.API_URL ?? 'http://localhost:8080/api/v1';
const HEALTH = API.replace(/\/api\/v1$/, '/actuator/health');
const VIEWER = { user: process.env.E2E_VIEWER_USER ?? 'viewer', pass: process.env.E2E_VIEWER_PASSWORD ?? 'viewer' };
const ADMIN = { user: process.env.E2E_ADMIN_USER ?? 'admin', pass: process.env.E2E_ADMIN_PASSWORD ?? 'admin' };

// Fecha fija que no coincide con datos reales de la base local; el stub sirve siempre la misma curva.
const STUB_DATE = '2025-01-15';
// Umbral poco habitual: solo lo superan las 18:00 (282,34) y las 19:00 (261,88) de la curva del stub.
const THRESHOLD = '250.07';
const THRESHOLD_LABEL = '250,07 €/MWh';

let backendUp = false;

/**
 * La petición GET del stream (no el preflight de CORS). Se espera la petición y no la respuesta:
 * Playwright no emite `response` mientras un stream SSE sigue abierto.
 */
const isStream = (r: Request) => r.method() === 'GET' && r.url().includes('/notifications/stream');

test.beforeAll(async ({ request }) => {
  backendUp = await request
    .get(HEALTH)
    .then((r) => r.ok())
    .catch(() => false);
});

async function tokenFor(request: APIRequestContext, who: { user: string; pass: string }) {
  const res = await request.post(`${API}/auth/login`, {
    data: { username: who.user, password: who.pass },
  });
  expect(res.ok(), `login de ${who.user}`).toBe(true);
  return ((await res.json()) as { token: string }).token;
}

/** Borra las alertas de prueba del usuario (también sus avisos, por cascada). */
async function deleteTestAlerts(request: APIRequestContext, token: string) {
  const headers = { Authorization: `Bearer ${token}` };
  const res = await request.get(`${API}/alerts?size=100`, { headers });
  const { content } = (await res.json()) as {
    content: { id: string; thresholdEurMwh: number }[];
  };
  for (const alert of content.filter((a) => a.thresholdEurMwh === Number(THRESHOLD))) {
    await request.delete(`${API}/alerts/${alert.id}`, { headers });
  }
}

test.describe('stream de avisos', () => {
  test.skip(!!process.env.BASE_URL, 'Necesita el backend local con el stub de REE (ver README)');

  test.beforeEach(() => {
    test.skip(!backendUp, `Backend no disponible en ${HEALTH}: arranca el stack local (ver README)`);
  });

  test('el aviso de alerta llega en vivo tras iniciar sesión', async ({ page, request }) => {
    // admin no tiene alertas propias: su historial solo contiene lo que crea este test.
    const token = await tokenFor(request, ADMIN);
    await deleteTestAlerts(request, token); // restos de una ejecución anterior fallida

    try {
      // El stream se abre al iniciar sesión, con la cabecera Authorization y sin token en la URL.
      const streamRequest = page.waitForRequest(isStream);
      const login = new LoginPage(page);
      await login.open();
      await login.login(ADMIN.user, ADMIN.pass);

      const stream = await streamRequest;
      expect(stream.url()).not.toContain('access_token');
      expect(await stream.headerValue('authorization')).toBe(`Bearer ${await bearerOf(page)}`);

      // Se navega desde el menú (sin recargar) para no cortar el stream que acaba de abrirse.
      const alerts = new AlertsPage(page);
      await alerts.openFromNav();
      await alerts.createAlert(THRESHOLD, 'ABOVE');
      await expect(alerts.alertRow(THRESHOLD_LABEL)).toBeVisible();

      // La ingesta de la fecha del stub dispara la alerta; el aviso llega por el stream abierto.
      const ingest = await request.post(`${API}/prices/ingest?date=${STUB_DATE}`, {
        headers: { Authorization: `Bearer ${token}` },
      });
      expect(ingest.ok()).toBe(true);
      const prices = await request.get(`${API}/prices?from=${STUB_DATE}&to=${STUB_DATE}`, {
        headers: { Authorization: `Bearer ${token}` },
      });
      expect(
        (await prices.json()).some((p: { priceEurMwh: number }) => p.priceEurMwh === 282.34),
        'el backend no usa el stub de REE: arráncalo con APP_REE_BASE_URL=http://localhost:9099',
      ).toBe(true);

      await expect(alerts.toasts().filter({ hasText: /alertas? disparadas?/ })).toContainText(
        'pico 282,34 €/MWh',
        { timeout: 20_000 },
      );
      // Y el historial se actualiza solo, sin recargar la página.
      await expect(alerts.notificationRow(`Por encima (≥) ${THRESHOLD_LABEL}`).first()).toBeVisible();
      await expect(alerts.notificationRow('15/01/2025 18:00')).toHaveCount(1);
    } finally {
      await deleteTestAlerts(request, token);
    }
  });

  test('al caducar la sesión se cierra el stream y se vuelve al login', async ({ page }) => {
    // El token real dura 1 h; se reduce lo que el cliente cree que le queda para no esperar.
    await page.route('**/auth/login', async (route) => {
      const response = await route.fetch();
      const body = JSON.stringify({ ...(await response.json()), expiresIn: 3 });
      // Sin el Content-Length original: el cuerpo nuevo es más corto y el navegador esperaría el resto.
      const { 'content-length': _length, ...headers } = response.headers();
      await route.fulfill({ status: response.status(), headers, body });
    });
    const aborted: string[] = [];
    page.on('requestfailed', (r) => {
      if (r.url().includes('/notifications/stream')) aborted.push(r.failure()?.errorText ?? '');
    });

    const streamRequest = page.waitForRequest(isStream);
    const login = new LoginPage(page);
    await login.open();
    await login.login(VIEWER.user, VIEWER.pass);
    await streamRequest;

    await expect(page).toHaveURL(/\/login/, { timeout: 15_000 });
    await expect(page.getByTestId('toast-item')).toContainText('Tu sesión ha caducado');
    await expect.poll(() => aborted.length, { timeout: 5_000 }).toBeGreaterThan(0);
  });
});

/** Token que la app guardó en sessionStorage al iniciar sesión. */
async function bearerOf(page: Page): Promise<string> {
  return page.evaluate(() => (JSON.parse(sessionStorage.getItem('auth') ?? '{}') as { token?: string }).token ?? '');
}
