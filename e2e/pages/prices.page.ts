import { Page, expect } from '@playwright/test';

export class PricesPage {
  constructor(private readonly page: Page) {}

  /** La pantalla de precios es la de inicio tras iniciar sesión. */
  async expectLoaded() {
    await expect(this.page).toHaveURL(/\/precios$/);
    await expect(this.page).toHaveTitle(/Precios/);
    await expect(this.page.getByTestId('nav-precios')).toHaveClass(/active/);
    await expect(this.page.getByTestId('btn-consultar')).toBeVisible();
  }
}
