import { defineConfig, devices } from '@playwright/test';

export default defineConfig({
  testDir: './tests',
  reporter: [['html', { open: 'never' }]],
  use: {
    baseURL: process.env.BASE_URL ?? 'http://localhost:4200',
    trace: 'on-first-retry',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: process.env.BASE_URL
    ? undefined
    : [
        {
          command: 'npm start --prefix ../frontend',
          url: 'http://localhost:4200',
          reuseExistingServer: true,
          timeout: 120_000,
        },
        {
          // Stub de REE para el test de alertas en vivo; el backend debe arrancar con
          // APP_REE_BASE_URL=http://localhost:9099 (ver README).
          command: 'node fixtures/ree-stub.mjs',
          url: 'http://localhost:9099/health',
          reuseExistingServer: true,
          timeout: 15_000,
        },
      ],
});
