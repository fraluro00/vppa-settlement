import { test } from '@playwright/test';
import { DashboardPage } from '../pages/dashboard.page';

test('el panel carga', async ({ page }) => {
  const dashboard = new DashboardPage(page);
  await dashboard.open();
  await dashboard.expectLoaded();
});
