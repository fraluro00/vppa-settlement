import { APIRequestContext, Page, Request, expect, test } from '@playwright/test';
import { AlertsPage } from '../pages/alerts.page';
import { LoginPage } from '../pages/login.page';
import { ADMIN, API, HEALTH, VIEWER, backendIsUp, tokenFor } from '../support/api';

/**
 * Aviso de alerta en vivo por SSE. Necesita el stack local (docker compose + backend + frontend) con el
 * backend apuntando al stub de REE: APP_REE_BASE_URL=http://localhost:9099 (ver README, «Stub de REE»).
 */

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
  backendUp = await backendIsUp(request);
});

type Alert = { id: string; thresholdEurMwh: number };
type Notification = { alertId: string; hour: string; priceEurMwh: number; direction: string };

const bearer = (token: string) => ({ Authorization: `Bearer ${token}` });

/** Las alertas de prueba del usuario (las que tienen el umbral de este test). */
async function testAlerts(request: APIRequestContext, token: string): Promise<Alert[]> {
  const res = await request.get(`${API}/alerts?size=100`, { headers: bearer(token) });
  const { content } = (await res.json()) as { content: Alert[] };
  return content.filter((a) => a.thresholdEurMwh === Number(THRESHOLD));
}

/** Borra las alertas de prueba (y, por cascada, sus avisos). */
async function deleteTestAlerts(request: APIRequestContext, token: string) {
  for (const alert of await testAlerts(request, token)) {
    await request.delete(`${API}/alerts/${alert.id}`, { headers: bearer(token) });
  }
}

/** Todos los avisos de una alerta, recorriendo las páginas de la API. */
async function notificationsOf(request: APIRequestContext, token: string, alertId: string) {
  const found: Notification[] = [];
  for (let page = 0; ; page++) {
    const res = await request.get(`${API}/alerts/notifications?page=${page}&size=100`, {
      headers: bearer(token),
    });
    const body = (await res.json()) as { content: Notification[]; totalPages: number };
    found.push(...body.content.filter((n) => n.alertId === alertId));
    if (page + 1 >= body.totalPages) return found;
  }
}

/** Token que la app guardó en sessionStorage al iniciar sesión. */
async function bearerOf(page: Page): Promise<string> {
  return page.evaluate(
    () => (JSON.parse(sessionStorage.getItem('auth') ?? '{}') as { token?: string }).token ?? '',
  );
}

test.describe('stream de avisos', () => {
  test.skip(!!process.env.BASE_URL, 'Necesita el backend local con el stub de REE (ver README)');

  test.beforeEach(() => {
    test.skip(!backendUp, `Backend no disponible en ${HEALTH}: arranca el stack local (ver README)`);
  });

  test('el aviso de alerta llega en vivo tras iniciar sesión', async ({ page, request }) => {
    // admin no tiene alertas propias, así que no se mezcla con las de otros usuarios.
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
      const totalBefore = await alerts.notificationsTotal();

      await alerts.createAlert(THRESHOLD, 'ABOVE');
      await expect(alerts.alertRow(THRESHOLD_LABEL)).toBeVisible();
      const [mine] = await testAlerts(request, token);

      // La ingesta de la fecha del stub dispara la alerta; el aviso llega por el stream abierto.
      const ingest = await request.post(`${API}/prices/ingest?date=${STUB_DATE}`, {
        headers: bearer(token),
      });
      expect(ingest.ok()).toBe(true);
      const prices = await request.get(`${API}/prices?from=${STUB_DATE}&to=${STUB_DATE}`, {
        headers: bearer(token),
      });
      expect(
        (await prices.json()).some((p: { priceEurMwh: number }) => p.priceEurMwh === 282.34),
        'el backend no usa el stub de REE: arráncalo con APP_REE_BASE_URL=http://localhost:9099',
      ).toBe(true);

      await expect(alerts.toasts().filter({ hasText: /alertas? disparadas?/ })).toContainText(
        'pico 282,34 €/MWh',
        { timeout: 20_000 },
      );

      // Los avisos de ESTA alerta (por su id): las 18:00 y las 19:00 de la curva, y solo esas.
      const received = await notificationsOf(request, token, mine.id);
      const byHour = received
        .map((n) => ({ hour: Date.parse(n.hour), price: n.priceEurMwh }))
        .sort((a, b) => a.hour - b.hour);
      expect(byHour).toEqual([
        { hour: Date.parse('2025-01-15T18:00:00+01:00'), price: 282.34 },
        { hour: Date.parse('2025-01-15T19:00:00+01:00'), price: 261.88 },
      ]);
      expect(received.every((n) => n.direction === 'ABOVE')).toBe(true);

      // El historial se actualiza solo, sin recargar: su total crece en, al menos, los 2 avisos de esta alerta.
      await expect
        .poll(() => alerts.notificationsTotal(), { timeout: 10_000 })
        .toBeGreaterThanOrEqual(totalBefore + 2);

      // Y la fila de esta alerta está en el historial, esté en la página que esté.
      const row = await alerts.findNotificationRow(
        '15/01/2025 18:00',
        `Por encima (≥) ${THRESHOLD_LABEL}`,
      );
      await expect(row).toBeVisible();
      await expect(row).toContainText('282,34 €/MWh');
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
