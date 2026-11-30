// Datos extremos para la pantalla /liquidaciones (skill break-ui), inyectados en la frontera de la API
// con page.route: no toca el backend ni el código de la app.
//
// Cómo se ejecuta (desde la raíz del repo; el frontend en :4200 y el backend en :8080):
//   mkdir -p /tmp/break-settlements
//   ADMIN_USER=admin ADMIN_PASSWORD=admin node e2e/fixtures/break-settlements.mjs /tmp/break-settlements
// Imprime métricas de desbordamiento por escenario y guarda una captura de cada uno en el directorio.
// Límites reales: counterparty VARCHAR(120); amount_eur NUMERIC(14,2) (12 dígitos enteros).
import { createRequire } from 'node:module';
const require = createRequire(import.meta.url); // resuelve playwright desde e2e/node_modules
const { chromium } = require('playwright');

const out = process.argv[2];
const BASE = process.env.BASE_URL ?? 'http://localhost:4200';
const USER = process.env.ADMIN_USER ?? 'admin';
const PASSWORD = process.env.ADMIN_PASSWORD ?? 'admin';
const LONG_NAME =
  'Parque-Eolico-Sierra-de-la-Demanda-Energias-Renovables-de-Castilla-y-Leon-Sociedad-Limitada'; // 91 chars, sin espacios
const MAX_NAME = ('Energías Renovables del Valle del Ebro y Navarra Sociedad Anónima ' + 'x'.repeat(60)).slice(0, 120); // 120 = VARCHAR(120)

const contract = (id, counterparty, type) => ({
  id, counterparty, type, technology: 'WIND', fixedPriceEurMwh: 50, capacityMw: 10,
  startDate: '2026-01-01', endDate: null,
});
const CONTRACTS = [
  contract('11111111-aaaa-bbbb-cccc-000000000001', LONG_NAME, 'VIRTUAL'),
  contract('11111111-aaaa-bbbb-cccc-000000000002', 'A', 'PAY_AS_PRODUCED'),
  contract('11111111-aaaa-bbbb-cccc-000000000003', 'Ñandú Energía Ünïcode 太陽光発電 ☀️', 'VIRTUAL'),
  contract('11111111-aaaa-bbbb-cccc-000000000004', MAX_NAME, 'VIRTUAL'),
];

const row = (n, period, amountEur, totalEnergyMwh, hoursSettled, expectedHours) => ({
  id: `s${n}`, contractId: CONTRACTS[0].id, period, amountEur, totalEnergyMwh, hoursSettled, expectedHours,
  complete: hoursSettled >= expectedHours,
});
const SETTLEMENTS = [
  row(1, '2026-12', 999999999999.99, 99999999999.99, 744, 744), // NUMERIC(14,2) máximo
  row(2, '2026-11', -999999999999.99, 0, 0, 720), // 0 de 720 horas
  row(3, '2026-10', 0, 0.01, 743, 744),
  row(4, '2026-09', -0.004, 1234.5, 1, 720),
  row(5, '2026-08', 1234.5, 800, 744, 744),
];

const REASONS = ['contrato no activo en el período', 'error interno'];
const manySkipped = Array.from({ length: 40 }, (_, i) => ({
  contractId: i < 4 ? CONTRACTS[i].id : `deadbeef-0000-0000-0000-${String(i).padStart(12, '0')}`,
  reason: i % 7 === 0 ? 'error interno: ' + 'timeout leyendo precios spot del período '.repeat(3).trim() : REASONS[i % 2],
}));
const RUN_MANY = { period: '2026-11', settled: [], skipped: manySkipped };
const RUN_ONE = { period: '2026-11', settled: [{ contractId: CONTRACTS[0].id, amountEur: 1, totalEnergyMwh: 1, hoursSettled: 1, expectedHours: 1, complete: true }], skipped: [] };
const CONFLICT = { detail: 'No hay precios cargados para el período 2026-11; liquide después de ingestar precios y vuelva a intentarlo cuando el ingestor de REE haya terminado de procesar la jornada' };

const page2 = (content, size = 20) => ({ content, page: 0, size, totalElements: content.length, totalPages: content.length ? 1 : 0 });

async function scenario(browser, name, { width, contracts = CONTRACTS, settlements = SETTLEMENTS, run = RUN_MANY, runStatus = 200, zoom = 1 }) {
  const ctx = await browser.newContext({ viewport: { width, height: 900 } });
  const page = await ctx.newPage();
  await page.goto(`${BASE}/login`);
  await page.getByTestId('input-username').fill(USER);
  await page.getByTestId('input-password').fill(PASSWORD);
  await page.getByTestId('btn-login').click();
  await page.waitForURL((u) => !u.pathname.includes('login'));
  await page.route('**/api/v1/contracts*', (r) => r.fulfill({ json: page2(contracts, 100) }));
  await page.route('**/api/v1/settlements/run*', (r) => r.fulfill({ status: runStatus, json: run }));
  await page.route(/\/api\/v1\/settlements\?.*/, (r) => r.fulfill({ json: page2(settlements) }));
  await page.goto(`${BASE}/liquidaciones`);
  await page.getByTestId('select-contract').or(page.getByTestId('state-no-contracts')).waitFor();
  await page.waitForTimeout(500);
  if (zoom !== 1) await page.evaluate((z) => (document.documentElement.style.fontSize = `${16 * z}px`), zoom);
  if (await page.getByTestId('btn-liquidar').count()) {
    await page.getByTestId('btn-liquidar').click();
    await page.waitForTimeout(500);
  }
  const m = await page.evaluate(() => {
    const doc = document.documentElement;
    const clipped = [];
    for (const el of document.querySelectorAll('.settlements-page *')) {
      const r = el.getBoundingClientRect();
      if (r.width && r.right > doc.clientWidth + 1 && !el.closest('.table-wrapper')) clipped.push(`${el.tagName.toLowerCase()}.${el.className}`.slice(0, 60));
    }
    const wrap = document.querySelector('.table-wrapper');
    return {
      pageOverflowX: doc.scrollWidth > doc.clientWidth,
      tableScrolls: wrap ? wrap.scrollWidth > wrap.clientWidth : null,
      outsideViewport: [...new Set(clipped)].slice(0, 6),
      badgeHeights: [...document.querySelectorAll('[data-testid="completeness"]')].map((b) => Math.round(b.getBoundingClientRect().height)),
      amountTexts: [...document.querySelectorAll('[data-testid="amount"]')].map((a) => a.textContent.trim()),
    };
  });
  console.log(`\n# ${name} (w=${width}${zoom !== 1 ? `, zoom=${zoom}` : ''})`);
  console.log(JSON.stringify(m));
  await page.screenshot({ path: `${out}/${name}-${width}.png`, fullPage: true });
  await ctx.close();
}

const browser = await chromium.launch();
for (const width of [1280, 800, 400, 320]) await scenario(browser, 'worst', { width });
await scenario(browser, 'worst-zoom', { width: 1280, zoom: 2 });
await scenario(browser, 'run-one', { width: 1280, run: RUN_ONE });
await scenario(browser, 'conflict', { width: 400, run: CONFLICT, runStatus: 409 });
await scenario(browser, 'empty', { width: 1280, settlements: [] });
await scenario(browser, 'no-contracts', { width: 1280, contracts: [] });
await browser.close();
