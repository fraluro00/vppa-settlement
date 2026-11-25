import {
  afterNextRender,
  ChangeDetectionStrategy,
  Component,
  effect,
  ElementRef,
  inject,
  input,
  OnDestroy,
  signal,
  viewChild,
} from '@angular/core';
import uPlot from 'uplot';
import { toChartData } from './price-math';
import { HourlyPrice } from './prices.types';

const CHART_HEIGHT = 320;

const Y_FMT = new Intl.NumberFormat('es-ES', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

const TIME_FMT = new Intl.DateTimeFormat('es-ES', {
  timeZone: 'Europe/Madrid',
  hour: '2-digit',
  minute: '2-digit',
  hour12: false,
});

const DATE_FMT = new Intl.DateTimeFormat('es-ES', {
  timeZone: 'Europe/Madrid',
  day: '2-digit',
  month: '2-digit',
});

/** Returns "HH:mm" or "dd/MM" (at midnight) in Europe/Madrid. */
function xTick(epochSec: number): string {
  const d = new Date(epochSec * 1000);
  const hhmm = TIME_FMT.format(d);
  return hhmm === '00:00' ? DATE_FMT.format(d) : hhmm;
}

@Component({
  selector: 'app-price-chart',
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './price-chart.component.html',
  styleUrl: './price-chart.component.scss',
})
export class PriceChartComponent implements OnDestroy {
  readonly prices = input.required<HourlyPrice[]>();

  private readonly host = inject(ElementRef<HTMLElement>);
  private readonly wrapperEl = viewChild.required<ElementRef<HTMLElement>>('wrapperEl');
  private readonly chartEl = viewChild.required<ElementRef<HTMLElement>>('chartEl');
  protected readonly hovered = signal<string | null>(null);

  private chart: uPlot | null = null;
  private observer: ResizeObserver | null = null;
  private lastWidth = 0;
  // Updated by effect before setData — setCursor closure always reads live values.
  private currentX: number[] = [];
  private currentY: (number | null)[] = [];

  constructor() {
    afterNextRender(() => this.initChart());

    effect(() => {
      const p = this.prices();
      const { x, y } = toChartData(p);
      this.currentX = x;
      this.currentY = y;
      if (this.chart) {
        this.chart.setData([x, y]);
      }
    });
  }

  private initChart(): void {
    const container = this.chartEl().nativeElement;
    const wrapper = this.wrapperEl().nativeElement;
    if (!container || !wrapper) return;

    const stroke =
      getComputedStyle(this.host.nativeElement).getPropertyValue('--color-primary').trim() ||
      '#1B7340';

    const initialWidth = Math.floor(wrapper.getBoundingClientRect().width) || 600;
    this.lastWidth = initialWidth;

    const { x, y } = toChartData(this.prices());
    this.currentX = x;
    this.currentY = y;

    const opts: uPlot.Options = {
      width: initialWidth,
      height: CHART_HEIGHT,
      tzDate: (ts) => uPlot.tzDate(new Date(ts * 1000), 'Europe/Madrid'),
      legend: { show: false },
      cursor: { points: { show: false } },
      series: [
        {},
        {
          label: 'Precio',
          stroke,
          width: 1.5,
          points: { show: false },
          spanGaps: false,
        },
      ],
      axes: [
        {
          // "HH:mm" for intra-day ticks; "dd/MM" at each day boundary (00:00 Madrid)
          values: (_u, splits) => splits.map(xTick),
          space: 60,
        },
        {
          // Thousands-separated es-ES numbers; unit shown once as axis label
          label: '€/MWh',
          size: 80,
          values: (_u, splits) => splits.map((v) => (v != null ? Y_FMT.format(v) : '')),
        },
      ],
      plugins: [
        {
          hooks: {
            setCursor: (u) => {
              const idx = u.cursor.idx;
              if (idx != null && this.currentY[idx] != null) {
                const time = TIME_FMT.format(new Date(this.currentX[idx] * 1000));
                this.hovered.set(`${time} — ${Y_FMT.format(this.currentY[idx])} €/MWh`);
              } else {
                this.hovered.set(null);
              }
            },
          },
        },
      ],
    };

    this.chart = new uPlot(opts, [x, y], container);

    // Observe wrapper (not chartEl): wrapper is overflow:hidden so its contentRect
    // reflects the layout-constrained width, breaking any potential feedback loop.
    this.observer = new ResizeObserver((entries) => {
      const w = Math.floor(entries[0].contentRect.width);
      if (w > 0 && w !== this.lastWidth) {
        this.lastWidth = w;
        this.chart?.setSize({ width: w, height: CHART_HEIGHT });
      }
    });
    this.observer.observe(wrapper);
  }

  ngOnDestroy(): void {
    this.observer?.disconnect();
    this.chart?.destroy();
  }
}
