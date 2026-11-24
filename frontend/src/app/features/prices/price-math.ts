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

export function toChartData(prices: HourlyPrice[]): ChartData {
  const x = prices.map((p) => new Date(p.hour).getTime() / 1000);
  const y = prices.map((p) => p.priceEurMwh);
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
  // localDate = "YYYY-MM-DD" in Madrid time.
  const start = new Date(`${localDate}T00:00:00Z`);
  const end = new Date(`${localDate}T23:00:00Z`);
  // Adjust to actual UTC times for 00:00 and 23:00 local Madrid.
  // We approximate by comparing offset at start of day UTC and end of day UTC.
  return getMadridOffsetMinutes(start) !== getMadridOffsetMinutes(end);
}

function formatOffset(offsetMinutes: number): string {
  const sign = offsetMinutes >= 0 ? '+' : '-';
  const abs = Math.abs(offsetMinutes);
  const hh = String(Math.floor(abs / 60)).padStart(2, '0');
  const mm = String(abs % 60).padStart(2, '0');
  return `${sign}${hh}:${mm}`;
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
