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
  ViewEncapsulation,
} from '@angular/core';
import uPlot from 'uplot';
import { toChartData } from './price-math';
import { HourlyPrice } from './prices.types';

const CHART_HEIGHT = 320;

@Component({
  selector: 'app-price-chart',
  changeDetection: ChangeDetectionStrategy.OnPush,
  encapsulation: ViewEncapsulation.None,
  template: `
    <div #chartEl class="price-chart__container" data-testid="price-chart"></div>
    @if (hovered()) {
      <div class="price-chart__hover numeric">{{ hovered() }}</div>
    }
  `,
  styles: `
    app-price-chart {
      display: block;
    }
    .price-chart__container {
      width: 100%;
    }
    .price-chart__hover {
      font-size: var(--text-sm);
      color: var(--color-text-secondary);
      padding: var(--space-1) var(--space-3);
      min-height: 1.4em;
    }
  `,
})
export class PriceChartComponent implements OnDestroy {
  readonly prices = input.required<HourlyPrice[]>();

  private readonly host = inject(ElementRef<HTMLElement>);
  private readonly chartEl = viewChild.required<ElementRef<HTMLElement>>('chartEl');
  protected readonly hovered = signal<string | null>(null);

  private chart: uPlot | null = null;
  private observer: ResizeObserver | null = null;
  // Kept in sync by the effect before setData so the setCursor closure always reads live values.
  private currentX: number[] = [];
  private currentY: number[] = [];

  constructor() {
    afterNextRender(() => {
      this.initChart();
    });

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
    if (!container) return;

    const stroke =
      getComputedStyle(this.host.nativeElement).getPropertyValue('--color-primary').trim() ||
      '#1B7340';

    const opts: uPlot.Options = {
      width: container.clientWidth || 600,
      height: CHART_HEIGHT,
      tzDate: (ts) => uPlot.tzDate(new Date(ts * 1000), 'Europe/Madrid'),
      legend: { show: false },
      cursor: {
        points: { show: false },
      },
      series: [
        {},
        {
          label: 'Precio',
          stroke,
          width: 1.5,
          points: { show: false },
        },
      ],
      axes: [
        {
          space: 60,
        },
        {
          values: (_u, vals) => vals.map((v) => (v != null ? `${v.toFixed(2)} €` : '')),
          size: 72,
        },
      ],
      plugins: [
        {
          hooks: {
            setCursor: (u) => {
              const idx = u.cursor.idx;
              // Uses this.currentX/currentY — always the live series, never a stale closure.
              if (idx != null && this.currentY[idx] != null) {
                const time = new Intl.DateTimeFormat('es-ES', {
                  timeZone: 'Europe/Madrid',
                  hour: '2-digit',
                  minute: '2-digit',
                }).format(new Date(this.currentX[idx] * 1000));
                this.hovered.set(`${time} — ${this.currentY[idx].toFixed(2)} €/MWh`);
              } else {
                this.hovered.set(null);
              }
            },
          },
        },
      ],
    };

    const { x, y } = toChartData(this.prices());
    this.currentX = x;
    this.currentY = y;
    this.chart = new uPlot(opts, [x, y], container);

    this.observer = new ResizeObserver((entries) => {
      const w = entries[0].contentRect.width;
      if (w > 0) this.chart?.setSize({ width: w, height: CHART_HEIGHT });
    });
    this.observer.observe(container);
  }

  ngOnDestroy(): void {
    this.observer?.disconnect();
    this.chart?.destroy();
  }
}
