import { ChartData, HourlyPrice, PriceSummary } from './prices.types';

export function computeSummary(prices: HourlyPrice[]): PriceSummary | null {
  if (prices.length === 0) return null;

  let sum = 0;
  let maxVal = prices[0].priceEurMwh;
  let maxHour = prices[0].hour;
  let minVal = prices[0].priceEurMwh;
  let minHour = prices[0].hour;

  for (const p of prices) {
    sum += p.priceEurMwh;
    if (p.priceEurMwh > maxVal) {
      maxVal = p.priceEurMwh;
      maxHour = p.hour;
    }
    if (p.priceEurMwh < minVal) {
      minVal = p.priceEurMwh;
      minHour = p.hour;
    }
  }

  return {
    avg: sum / prices.length,
    max: { value: maxVal, hour: maxHour },
    min: { value: minVal, hour: minHour },
  };
}

const ONE_HOUR_S = 3600;

export function toChartData(prices: HourlyPrice[]): ChartData {
  // Sort by epoch so uPlot always receives strictly ascending x values.
  const sorted = [...prices].sort(
    (a, b) => new Date(a.hour).getTime() - new Date(b.hour).getTime(),
  );

  const x: number[] = [];
  const y: (number | null)[] = [];

  for (let i = 0; i < sorted.length; i++) {
    const epochSec = new Date(sorted[i].hour).getTime() / 1000;

    // Insert a null break if the gap to the previous point exceeds 1 h,
    // so uPlot cuts the line instead of drawing a long diagonal.
    if (i > 0 && epochSec - x[x.length - 1] > ONE_HOUR_S + 60) {
      x.push(epochSec - 1); // synthetic point just before the gap
      y.push(null);
    }

    x.push(epochSec);
    y.push(sorted[i].priceEurMwh);
  }

  return { x, y };
}

function getMadridOffsetMinutes(date: Date): number {
  // Extracts UTC offset of Europe/Madrid for a given instant via Intl.
  const fmt = new Intl.DateTimeFormat('en-GB', {
    timeZone: 'Europe/Madrid',
    timeZoneName: 'longOffset',
    year: 'numeric',
  });
  const parts = fmt.formatToParts(date);
  const tz = parts.find((p) => p.type === 'timeZoneName')?.value ?? 'GMT+00:00';
  // tz looks like "GMT+02:00" or "GMT+01:00"
  const match = tz.match(/GMT([+-])(\d{2}):(\d{2})/);
  if (!match) return 0;
  const sign = match[1] === '+' ? 1 : -1;
  return sign * (parseInt(match[2]) * 60 + parseInt(match[3]));
}

function isMadridDSTTransitionDay(localDate: string): boolean {
  // localDate = "YYYY-MM-DD" in Madrid local time.
  // We probe the UTC instants YYYY-MM-DDT00:00Z and YYYY-MM-DDT23:00Z.
  // This works because Spain (UTC+1/+2) always transitions at 01:00 UTC
  // (= 02:00 winter → 03:00 summer in spring, or 03:00 summer → 02:00 winter in autumn).
  // 01:00 UTC falls strictly between 00:00 Z and 23:00 Z, so a different offset
  // at those two probes reliably identifies the transition day and no adjacent day.
  const start = new Date(`${localDate}T00:00:00Z`);
  const end = new Date(`${localDate}T23:00:00Z`);
  return getMadridOffsetMinutes(start) !== getMadridOffsetMinutes(end);
}

function formatOffset(offsetMinutes: number): string {
  const sign = offsetMinutes >= 0 ? '+' : '-';
  const abs = Math.abs(offsetMinutes);
  const hh = String(Math.floor(abs / 60)).padStart(2, '0');
  const mm = String(abs % 60).padStart(2, '0');
  return `${sign}${hh}:${mm}`;
}

export function formatMadridDate(iso: string): string {
  return new Intl.DateTimeFormat('es-ES', {
    timeZone: 'Europe/Madrid',
    day: '2-digit',
    month: '2-digit',
  }).format(new Date(iso));
}

/** "HH:MM · dd/MM" — includes offset suffix on DST-transition days. */
export function formatMadridHourDate(iso: string): string {
  return `${formatMadridHour(iso)} · ${formatMadridDate(iso)}`;
}

export function formatMadridHour(iso: string): string {
  const date = new Date(iso);

  const timeFmt = new Intl.DateTimeFormat('en-GB', {
    timeZone: 'Europe/Madrid',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  });
  const hhmm = timeFmt.format(date); // "HH:MM"

  // Determine the local Madrid date for this instant.
  const dateFmt = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Europe/Madrid',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  });
  const localDate = dateFmt.format(date); // "YYYY-MM-DD"

  if (!isMadridDSTTransitionDay(localDate)) {
    return hhmm;
  }

  const offsetMinutes = getMadridOffsetMinutes(date);
  return `${hhmm} (${formatOffset(offsetMinutes)})`;
}
