import { Page, expect } from '@playwright/test';

export class AlertsPage {
  constructor(private readonly page: Page) {}

  async open() {
    await this.page.goto('/alertas');
    await expect(this.page.getByTestId('alerts-section')).toBeVisible();
  }

  /** Navega con el enlace «Alertas» del menú: no recarga la aplicación, así que el stream sigue abierto. */
  async openFromNav() {
    await this.page.getByTestId('nav-alertas').click();
    await expect(this.page.getByTestId('alerts-section')).toBeVisible();
  }

  /** Crea una alerta desde el formulario. `direction`: ABOVE (por encima) o BELOW (por debajo). */
  async createAlert(threshold: string, direction: 'ABOVE' | 'BELOW' = 'ABOVE') {
    await this.page.getByTestId('input-threshold').fill(threshold);
    await this.page.getByTestId('select-direction').selectOption(direction);
    await this.page.getByTestId('btn-crear').click();
  }

  alertRow(text: string) {
    return this.page.getByTestId('alerts-table').locator('tbody tr', { hasText: text }).first();
  }

  notificationRow(text: string) {
    return this.page.getByTestId('notifications-table').locator('tbody tr', { hasText: text });
  }

  toasts() {
    return this.page.getByTestId('toast-item');
  }
}
