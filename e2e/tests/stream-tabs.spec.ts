import { Page, Request, expect, test } from '@playwright/test';
import { LoginPage } from '../pages/login.page';
import { HEALTH, VIEWER, backendIsUp } from '../support/api';

/**
 * El servidor admite 3 streams por usuario: al abrir el cuarto cierra el más antiguo avisando con «replaced».
 * Ese cliente no debe reconectar solo (si lo hiciera, las pestañas se turnarían sin fin), sino mostrar
 * «Abierto en otra pestaña» con un botón para recuperarlo. Necesita el stack local (ver README).
 */
const isStream = (r: Request) => r.method() === 'GET' && r.url().includes('/notifications/stream');

let backendUp = false;

test.beforeAll(async ({ request }) => {
  backendUp = await backendIsUp(request);
});

test.describe('varias pestañas del mismo usuario', () => {
  test.skip(!!process.env.BASE_URL, 'Necesita el backend local (ver README)');

  test.beforeEach(() => {
    test.skip(!backendUp, `Backend no disponible en ${HEALTH}: arranca el stack local (ver README)`);
  });

  test('la cuarta pestaña sustituye a la primera, que no reconecta, y «Reconectar aquí» la recupera', async ({
    browser,
  }) => {
    const context = await browser.newContext();
    const tabs: { page: Page; streamRequests: () => number }[] = [];
    const status = (i: number) => tabs[i].page.getByTestId('live-status');

    try {
      for (let i = 0; i < 4; i++) {
        const page = await context.newPage(); // cada pestaña tiene su sessionStorage: inicia sesión por su cuenta
        let count = 0;
        page.on('request', (r) => {
          if (isStream(r)) count++;
        });
        tabs.push({ page, streamRequests: () => count });
        const login = new LoginPage(page);
        await login.open();
        await login.login(VIEWER.user, VIEWER.pass);
        if (i < 3) await expect(status(i)).toContainText('En vivo');
      }

      // La primera ha sido sustituida y avisa; las otras tres siguen en vivo.
      await expect(status(0)).toContainText('Abierto en otra pestaña');
      await expect(tabs[0].page.getByTestId('btn-live-reconnect')).toBeVisible();
      for (const i of [1, 2, 3]) {
        await expect(status(i)).toContainText('En vivo');
        await expect(tabs[i].page.getByTestId('btn-live-reconnect')).toHaveCount(0);
      }

      // Sin ping-pong: con el backoff de 1 s, cualquier reconexión en bucle ya habría ocurrido varias veces.
      await tabs[0].page.waitForTimeout(5_000);
      expect(tabs.map((t) => t.streamRequests())).toEqual([1, 1, 1, 1]);
      await expect(status(0)).toContainText('Abierto en otra pestaña');

      // «Reconectar aquí»: la primera vuelve a estar en vivo y sustituye a la más antigua de las demás.
      await tabs[0].page.getByTestId('btn-live-reconnect').click();
      await expect(status(0)).toContainText('En vivo');
      await expect(status(1)).toContainText('Abierto en otra pestaña');
      await expect(tabs[0].page.getByTestId('btn-live-reconnect')).toHaveCount(0);

      await tabs[0].page.waitForTimeout(5_000);
      expect(tabs.map((t) => t.streamRequests())).toEqual([2, 1, 1, 1]);
      for (const i of [2, 3]) await expect(status(i)).toContainText('En vivo');
    } finally {
      await context.close();
    }
  });
});
