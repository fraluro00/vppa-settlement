// Stub de la API de precios de REE (https://apidatos.ree.es), sin dependencias.
//
// Sirve el widget «Precio mercado spot» (id 600) con una curva horaria fija para la fecha que pide el
// backend, así que sirve para dos cosas:
//   · los tests e2e (e2e/tests/alerts-live.spec.ts), con una fecha fija que no coincide con datos reales;
//   · plan B de la demo si REE falla (los precios son sintéticos).
// En los días de cambio de hora devuelve 24 horas consecutivas desde la medianoche, no 23 o 25.
//
// Uso (puerto 9099 por defecto, REE_STUB_PORT para cambiarlo):
//   node e2e/fixtures/ree-stub.mjs
//   APP_REE_BASE_URL=http://localhost:9099 ./mvnw spring-boot:run     # en backend/
// Ver README, apartado «Stub de REE».
import http from 'node:http';

const PORT = Number(process.env.REE_STUB_PORT ?? 9099);
const SPOT_PATH = '/es/datos/mercados/precios-mercados-tiempo-real';

/** Curva de 24 horas (€/MWh): valle nocturno, rampa de mañana y pico de tarde de 282,34 a las 18:00. */
export const PRICES = [
  98.12, 91.4, 88.05, 85.77, 86.3, 92.11, 110.54, 142.88, 168.2, 151.75, 133.4, 120.65, 118.9, 125.3,
  131.77, 147.62, 189.45, 245.1, 282.34, 261.88, 214.03, 176.5, 140.22, 112.81,
];

/** Desfase de Europe/Madrid (minutos) en un instante. */
function madridOffsetMinutes(epochMs) {
  const parts = new Intl.DateTimeFormat('en-GB', {
    timeZone: 'Europe/Madrid',
    timeZoneName: 'longOffset',
    year: 'numeric',
  }).formatToParts(new Date(epochMs));
  const tz = parts.find((p) => p.type === 'timeZoneName')?.value ?? 'GMT+00:00';
  const [, sign, hh, mm] = tz.match(/GMT([+-])(\d{2}):(\d{2})/) ?? [];
  return hh === undefined ? 0 : (sign === '+' ? 1 : -1) * (Number(hh) * 60 + Number(mm));
}

const pad = (n) => String(n).padStart(2, '0');

/** Las 24 horas del día `YYYY-MM-DD` (hora de Madrid) con su precio y su desfase. */
export function dayValues(day) {
  const [y, m, d] = day.split('-').map(Number);
  const utcMidnight = Date.UTC(y, m - 1, d);
  const midnight = utcMidnight - madridOffsetMinutes(utcMidnight) * 60_000;
  return PRICES.map((value, hour) => {
    const instant = midnight + hour * 3_600_000;
    const offset = madridOffsetMinutes(instant);
    const local = new Date(instant + offset * 60_000);
    const sign = offset >= 0 ? '+' : '-';
    const abs = Math.abs(offset);
    const datetime =
      `${local.getUTCFullYear()}-${pad(local.getUTCMonth() + 1)}-${pad(local.getUTCDate())}` +
      `T${pad(local.getUTCHours())}:${pad(local.getUTCMinutes())}:00.000` +
      `${sign}${pad(Math.floor(abs / 60))}:${pad(abs % 60)}`;
    return { value, percentage: 1, datetime };
  });
}

/** Respuesta con la forma que lee ReeClient: included[] con el widget "600" y sus values. */
export function spotResponse(day) {
  return {
    data: {
      type: 'Precios mercado peninsular en tiempo real',
      id: 'mer13',
      attributes: { title: 'Precios mercado peninsular en tiempo real', description: null },
    },
    included: [
      {
        type: 'Precio mercado spot',
        id: '600',
        groupId: null,
        attributes: {
          title: 'Precio mercado spot',
          magnitude: 'price',
          composite: false,
          values: dayValues(day),
        },
      },
    ],
  };
}

function send(res, status, body, type = 'application/json') {
  res.writeHead(status, { 'Content-Type': type });
  res.end(typeof body === 'string' ? body : JSON.stringify(body));
}

const server = http.createServer((req, res) => {
  const url = new URL(req.url ?? '/', `http://${req.headers.host ?? 'localhost'}`);
  console.log(`[ree-stub] ${req.method} ${url.pathname}${url.search}`);

  if (url.pathname === '/health') return send(res, 200, 'ok', 'text/plain');
  if (req.method !== 'GET' || url.pathname !== SPOT_PATH) {
    return send(res, 404, { errors: [{ title: 'No encontrado' }] });
  }

  const day = (url.searchParams.get('start_date') ?? '').slice(0, 10);
  if (!/^\d{4}-\d{2}-\d{2}$/.test(day) || Number.isNaN(Date.parse(day))) {
    return send(res, 400, { errors: [{ title: 'start_date inválido (YYYY-MM-DDTHH:mm)' }] });
  }
  send(res, 200, spotResponse(day));
});

// Solo arranca si se ejecuta directamente (así se puede importar `spotResponse` desde otros scripts).
if (import.meta.url === new URL(process.argv[1] ?? '', 'file://').href) {
  server.listen(PORT, () => console.log(`[ree-stub] escuchando en http://localhost:${PORT}`));
  for (const signal of ['SIGINT', 'SIGTERM']) process.on(signal, () => server.close(() => process.exit(0)));
}
