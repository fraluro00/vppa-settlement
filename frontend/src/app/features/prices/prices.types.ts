// priceEurMwh es number JSON (BigDecimal sin WRITE_BIGDECIMAL_AS_STRING en el backend).
export interface HourlyPrice {
  hour: string;
  priceEurMwh: number;
}

export interface IngestResult {
  date: string;
  hours: number;
}

export interface PriceSummary {
  avg: number;
  max: { value: number; hour: string };
  min: { value: number; hour: string };
}

export interface ChartData {
  x: number[]; // epoch seconds UTC, strictly ascending
  y: (number | null)[]; // null = gap (uPlot cuts the line with spanGaps:false)
}
