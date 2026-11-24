# ADR 0005 — Librería de gráficas para el panel de precios

**Fecha:** 2026-11-24  
**Estado:** Aceptado

## Contexto

T17 necesita una gráfica de líneas con el precio horario de REE para un rango de hasta 31 días. El eje temporal debe respetar `Europe/Madrid`, incluyendo los días del cambio de hora (25 horas el último domingo de octubre, 23 el último domingo de marzo). El panel es una herramienta interna de datos —no pública— así que el peso del bundle y la compatibilidad con Angular 22 zoneless/standalone son los criterios principales.

## Alternativas evaluadas

| Librería | Bundle (gzip aprox.) | DST Europe/Madrid | Compatibilidad Angular 22 zoneless | A11y |
|---|---|---|---|---|
| **uPlot 1.6** | **~15 KB** | Hook `tzDate` nativo; la serie se envía en epoch UTC y uPlot proyecta en la zona pedida | Vanilla JS; sin wrapper ni Zone.js | Canvas; pobre de forma nativa |
| Chart.js 4.5 + chartjs-adapter-date-fns + date-fns-tz | ~95 KB | Adaptador con `zone` DST-aware | Funciona standalone; requiere más boilerplate | Canvas; plugin a11y limitado |
| ApexCharts 4 + ng-apexcharts | ~130 KB | Vía `Intl.DateTimeFormat` en opciones de eje | Wrapper; dependencias transitivas | SVG; mejor |

## Decisión

**uPlot 1.6** sin wrapper Angular.

Es 6× más ligero que Chart.js sin ofrecer menos en este caso de uso (una sola gráfica de líneas, sin zoom colaborativo ni plugins complejos). La gestión de DST es de primera clase: se pasa la serie en timestamps UTC y el hook `tzDate: ts => uPlot.tzDate(new Date(ts * 1000), 'Europe/Madrid')` proyecta cada punto en Madrid, de modo que un rango que incluya el 25/10 muestra 25 puntos y el 29/03 muestra 23 sin lógica adicional en el frontend.

## Consecuencias

- Se escribe un `PriceChartComponent` standalone (`OnPush`, `input()` signals) que crea/destruye uPlot en `afterNextRender`/`ngOnDestroy` y ajusta el ancho con `ResizeObserver`.
- **Accesibilidad**: el canvas no es navegable por lector de pantalla; se cubre con un botón «Ver como tabla» que alterna la gráfica con una `<table class="data-table">` visible (no `sr-only`), navegable con teclado y con las mismas horas y precios.
- **CSS**: `node_modules/uplot/dist/uPlot.min.css` se añade al array `styles` de `angular.json` (mismo patrón que `@fontsource/*`), no con `@import` en `styles.scss`.
- El formateador de hora `formatMadridHour(iso)` detecta si el día local tiene cambio de hora comparando el offset de Madrid a las `00:00` y `23:00` de ese día con `Intl.DateTimeFormat`; si difieren, añade el offset entre paréntesis para que las dos `02:00` del 25/10 sean distinguibles en la tabla.
