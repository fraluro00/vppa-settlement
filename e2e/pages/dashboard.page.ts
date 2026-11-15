import { Page, expect } from '@playwright/test';

export class DashboardPage {
  constructor(private readonly page: Page) {}

  async open() {
    await this.page.goto('/panel');
  }

  async expectLoaded() {
    await expect(this.page.getByRole('heading', { name: 'Panel' })).toBeVisible();
  }
}
