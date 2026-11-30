// Datos extremos para la pantalla /alertas (skill break-ui), inyectados en la frontera de la API
// con page.route: no toca el backend ni el código de la app.
//
// Cómo se ejecuta (desde la raíz del repo; frontend en :4200 y backend en :8080):
//   mkdir -p /tmp/break-alerts
//   ADMIN_USER=admin ADMIN_PASSWORD=admin node e2e/fixtures/break-alerts.mjs /tmp/break-alerts
// Imprime métricas de desbordamiento y de foco por escenario y guarda una captura de cada uno.
// Límites reales: umbral @Digits(integer = 8, fraction = 2) → ±99.999.999,99; páginas de hasta 100.
import { createRequire } from 'node:module';
const require = createRequire(import.meta.url); // resuelve playwright desde e2e/node_modules
const { chromium } = require('playwright');

const out = process.argv[2];
const BASE = process.env.BASE_URL ?? 'http://localhost:4200';
const USER = process.env.ADMIN_USER ?? 'admin';
const PASSWORD = process.env.ADMIN_PASSWORD ?? 'admin';

const id = (n) => `${String(n).padStart(8, '0')}-aaaa-bbbb-cccc-dddddddddddd`;
const alert = (n, thresholdEurMwh, direction, active = true) => ({ id: id(n), owner: USER, thresholdEurMwh, direction, active });

// Mezcla de fallos repartida por las primeras filas, como en datos reales.
const WORST_ALERTS = [
  alert(1, 99999999.99, 'ABOVE'), // máximo
  alert(2, -99999999.99, 'BELOW', false), // mínimo, inactiva
  alert(3, 0, 'ABOVE'), // cero
  alert(4, -0.25, 'BELOW'), // negativo con decimales
  alert(5, 0.01, 'BELOW', false), // un céntimo
  alert(6, 1234.5, 'ABOVE'), // 4 cifras (separador de miles)
];
const note = (n, alertN, hour, priceEurMwh, direction) => ({ id: `n${n}`, alertId: id(alertN), hour, priceEurMwh, direction });
const WORST_NOTES = [
  note(1, 1, '2026-12-31T23:30:00Z', 99999999.99, 'ABOVE'), // cambia de día al pasar a Madrid
  note(2, 2, '2026-03-29T01:00:00Z', -99999999.99, 'BELOW'), // cambio de hora
  note(3, 99, '2026-07-01T10:00:00Z', -0.01, 'BELOW'), // alerta fuera de la búsqueda (respaldo)
  note(4, 3, '2026-11-30T19:00:00Z', 0, 'ABOVE'),
  note(5, 6, '2026-01-01T00:00:00Z', 1234.5, 'ABOVE'),
];

const pageOf = (content, p, size, total = content.length) => ({ content, page: p, size, totalElements: total, totalPages: Math.ceil(total / size) });
const MANY_ALERTS = Array.from({ length: 45 }, (_, i) => alert(100 + i, (i - 20) * 7.5, i % 2 ? 'ABOVE' : 'BELOW', i % 3 !== 0));
const MANY_NOTES = Array.from({ length: 1000 }, (_, i) => note(i, 100 + (i % 45), new Date(Date.UTC(2026, 10, 1, 0) + i * 3600e3).toISOString(), 40 + (i % 160), i % 2 ? 'ABOVE' : 'BELOW'));

function slice(all, url) {
  const u = new URL(url);
  const p = Number(u.searchParams.get('page') ?? 0);
  const s = Number(u.searchParams.get('size') ?? 20);
  return pageOf(all.slice(p * s, p * s + s), p, s, all.length);
}

const browser = await chromium.launch();

async function open({ width, zoom = 1, alerts = WORST_ALERTS, notes = WORST_NOTES, alertsStatus = 200, notesStatus = 200, loading = false }) {
  const ctx = await browser.newContext({ viewport: { width, height: 900 }, reducedMotion: 'reduce' });
  const page = await ctx.newPage();
  await page.goto(`${BASE}/login`);
  await page.getByTestId('input-username').fill(USER);
  await page.getByTestId('input-password').fill(PASSWORD);
  await page.getByTestId('btn-login').click();
  await page.waitForURL((u) => !u.pathname.includes('login'));
  await page.route(/\/api\/v1\/alerts\?.*/, (r) => (loading ? new Promise(() => {}) : r.fulfill({ status: alertsStatus, json: alertsStatus === 200 ? slice(alerts, r.request().url()) : { detail: 'Fallo simulado' } })));
  await page.route(/\/api\/v1\/alerts\/notifications\?.*/, (r) => (loading ? new Promise(() => {}) : r.fulfill({ status: notesStatus, json: notesStatus === 200 ? slice(notes, r.request().url()) : { detail: 'Fallo simulado' } })));
  await page.route(/\/api\/v1\/alerts\/[0-9a-f-]{36}$/, (r) => r.fulfill({ status: 204 }));
  // El alta también se simula: el fixture nunca escribe en el backend.
  await page.route(/\/api\/v1\/alerts$/, (r) => (r.request().method() === 'POST' ? r.fulfill({ status: 201, json: { ...r.request().postDataJSON(), id: id(999), owner: USER, active: true } }) : r.continue()));
  await page.goto(`${BASE}/alertas`);
  await page.waitForTimeout(800);
  if (zoom !== 1) await page.evaluate((z) => (document.documentElement.style.fontSize = `${16 * z}px`), zoom);
  return { ctx, page };
}

async function metrics(page) {
  return page.evaluate(() => {
    const doc = document.documentElement;
    const outside = [...document.querySelectorAll('.alerts-page *')]
      .filter((e) => e.getBoundingClientRect().width && e.getBoundingClientRect().right > doc.clientWidth + 1 && !e.closest('.table-wrapper'))
      .map((e) => `${e.tagName.toLowerCase()}.${String(e.className).split(' ')[0]}`);
    return {
      pageOverflowX: doc.scrollWidth > doc.clientWidth,
      tablesScroll: [...document.querySelectorAll('.table-wrapper')].map((w) => w.scrollWidth > w.clientWidth),
      outsideViewport: [...new Set(outside)].slice(0, 6),
      // Celdas recortadas con ellipsis (layout fijo): cada una debe llevar su title.
      truncated: [...document.querySelectorAll('.table--fixed td, .table--fixed th')]
        .filter((el) => el.scrollWidth > el.clientWidth + 1)
        .map((el) => ({ text: el.textContent.trim().slice(0, 28), title: Boolean(el.getAttribute('title')) })),
    };
  });
}

async function shot(page, name, width) {
  await page.screenshot({ path: `${out}/${name}-${width}.png`, fullPage: true });
}

// 1. Peor caso a varios anchos y con zoom alto
for (const [width, zoom] of [[1280, 1], [900, 1], [800, 1], [400, 1], [320, 1], [1280, 2]]) {
  const { ctx, page } = await open({ width, zoom });
  console.log(`\n# peor caso w=${width}${zoom !== 1 ? ` zoom=${zoom}` : ''}`, JSON.stringify(await metrics(page)));
  console.log('  umbrales:', JSON.stringify(await page.locator('[data-testid="alerts-table"] tbody tr td.numeric').allInnerTexts()));
  console.log('  alertas de avisos:', JSON.stringify(await page.getByTestId('notification-alert').allInnerTexts()));
  console.log('  horas:', JSON.stringify(await page.getByTestId('notification-hour').allInnerTexts()));
  await shot(page, zoom === 1 ? 'peor' : 'peor-zoom', width);
  await ctx.close();
}

// 2. Confirmación de borrado: foco, Escape y anchos estrechos
for (const width of [1280, 900, 400, 320]) {
  const { ctx, page } = await open({ width });
  await page.getByTestId('btn-borrar').first().click();
  await page.waitForTimeout(200);
  const focused = await page.evaluate(() => document.activeElement?.getAttribute('data-testid'));
  console.log(`\n# confirmación w=${width} foco=${focused}`, JSON.stringify(await metrics(page)));
  await shot(page, 'confirmar', width);
  await page.keyboard.press('Escape');
  await page.waitForTimeout(200);
  const back = await page.evaluate(() => document.activeElement?.getAttribute('data-delete-id'));
  console.log(`  tras Escape foco en Borrar de la fila: ${back === id(1)}`);
  await ctx.close();
}

// 3. Formulario con valores extremos
{
  const { ctx, page } = await open({ width: 400 });
  for (const value of ['123456789', '-0.25', '0', '10.123', '99999999.99', '-99999999.99']) {
    await page.getByTestId('input-threshold').fill(value);
    await page.getByTestId('btn-crear').click();
    await page.waitForTimeout(400); // deja terminar la respuesta simulada y el reset del formulario
    const err = await page.getByTestId('error-threshold').allInnerTexts();
    console.log(`  umbral ${value.padEnd(12)} → ${err.length ? err[0].trim() : 'sin error'}`);
  }
  await page.getByTestId('input-threshold').fill('123456789');
  await page.getByTestId('btn-crear').click();
  await page.waitForTimeout(150);
  await shot(page, 'formulario-error', 400);
  await ctx.close();
}

// 4. Listas grandes, vacías, con error y cargando
{
  const { ctx, page } = await open({ width: 1280, alerts: MANY_ALERTS, notes: MANY_NOTES });
  console.log('\n# 45 alertas y 1000 avisos');
  console.log('  paginadores:', JSON.stringify(await page.locator('.paginator-info').allInnerTexts()));
  await page.locator('[data-testid="notifications-section"] [data-testid="pagination-next"]').click();
  await page.waitForTimeout(400);
  console.log('  tras Siguiente (avisos):', JSON.stringify(await page.locator('[data-testid="notifications-section"] .paginator-info').allInnerTexts()));
  await shot(page, 'grande', 1280);
  // El alta (sticky) sigue a la vista cuando la lista es larga; en estrecho va primero y no se pega.
  for (const width of [1280, 900]) {
    await page.setViewportSize({ width, height: 900 });
    await page.evaluate(() => window.scrollTo(0, 500));
    await page.waitForTimeout(200);
    const top = await page.getByTestId('new-alert').evaluate((el) => Math.round(el.getBoundingClientRect().top));
    const order = await page.evaluate(() => {
      const list = document.querySelector('[data-testid="alerts-section"]').getBoundingClientRect();
      const form = document.querySelector('[data-testid="new-alert"]').getBoundingClientRect();
      return form.top < list.top ? 'alta primero' : form.left > list.left ? 'alta a la derecha' : 'lista primero';
    });
    console.log(`  w=${width} scroll=500: alta top=${top}px (${order})`);
  }
  await ctx.close();
}
for (const [name, opts] of [
  ['vacio', { alerts: [], notes: [] }],
  ['error', { alertsStatus: 500, notesStatus: 500 }],
  ['cargando', { loading: true }],
  ['una', { alerts: WORST_ALERTS.slice(0, 1), notes: WORST_NOTES.slice(0, 1) }],
]) {
  const { ctx, page } = await open({ width: 1280, ...opts });
  console.log(`\n# ${name}`, JSON.stringify(await metrics(page)));
  await shot(page, name, 1280);
  await ctx.close();
}

await browser.close();
