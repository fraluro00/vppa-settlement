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
