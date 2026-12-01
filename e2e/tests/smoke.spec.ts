import { expect, test } from '@playwright/test';
import { LoginPage } from '../pages/login.page';
import { PricesPage } from '../pages/prices.page';
import { ADMIN, HEALTH, backendIsUp } from '../support/api';

test('sin sesión se pide iniciar sesión y, tras entrar, carga la pantalla de precios', async ({
  page,
  request,
}) => {
  await page.goto('/');
  await expect(page).toHaveURL(/\/login/);

  test.skip(!(await backendIsUp(request)), `Backend no disponible en ${HEALTH}: arranca el stack local (ver README)`);

  await new LoginPage(page).login(ADMIN.user, ADMIN.pass);
  await new PricesPage(page).expectLoaded();
});
