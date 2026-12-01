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

  /** Total de avisos del historial (0 si está vacío), leído del paginador sin cambiar de página. */
  async notificationsTotal(): Promise<number> {
    const empty = this.page.getByTestId('notifications-empty');
    const info = this.page.getByTestId('notifications-section').locator('.paginator-info');
    await expect(empty.or(info)).toBeVisible();
    if (await empty.isVisible()) return 0;
    const match = (await info.innerText()).match(/de\s+(\d+)\s+avis/);
    return Number(match?.[1] ?? 0);
  }

  /**
   * Fila del historial que contiene todos los textos dados. Recorre las páginas con «Siguiente», así que
   * no depende de que el aviso esté en la primera (el historial va ordenado por hora, de más reciente a más antigua).
   */
  async findNotificationRow(...texts: string[]) {
    const section = this.page.getByTestId('notifications-section');
    let rows = section.locator('tbody tr');
    for (const text of texts) rows = rows.filter({ hasText: text });

    const pageLabel = section.getByTestId('pagination-page');
    const next = section.getByTestId('pagination-next');
    for (let guard = 0; guard < 200 && (await rows.count()) === 0; guard++) {
      if (await next.isDisabled()) break;
      const before = await pageLabel.innerText();
      await next.click();
      await expect(pageLabel).not.toHaveText(before);
    }
    return rows.first();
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
