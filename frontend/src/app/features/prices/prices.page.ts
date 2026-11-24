import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import {
  AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { AuthService } from '../../core/auth/auth.service';
import { ToastService } from '../../core/toast/toast.service';
import { problemDetail } from '../../core/auth/problem-detail';
import { PricesService } from './prices.service';
import { EurMwhPipe } from '../../core/pipes/eur-mwh.pipe';
import { PriceChartComponent } from './price-chart.component';
import {
  computeSummary,
  formatMadridDate,
  formatMadridHour,
  formatMadridHourDate,
} from './price-math';
import { HourlyPrice } from './prices.types';

function toDateString(d: Date): string {
  return d.toISOString().slice(0, 10);
}

function rangeOrderValidator(group: AbstractControl): ValidationErrors | null {
  const from = group.get('from')?.value as string;
  const to = group.get('to')?.value as string;
  if (!from || !to) return null;
  return from > to ? { rangeOrder: true } : null;
}

function maxRangeValidator(group: AbstractControl): ValidationErrors | null {
  const from = group.get('from')?.value as string;
  const to = group.get('to')?.value as string;
  if (!from || !to) return null;
  // YYYY-MM-DD strings are parsed as UTC midnight, so the division is exact.
  // Math.round guards against any sub-ms floating-point drift.
  const diff = Math.round((new Date(to).getTime() - new Date(from).getTime()) / 86_400_000);
  return diff > 30 ? { maxRange: true } : null;
}

@Component({
  selector: 'app-prices-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, PriceChartComponent, EurMwhPipe],
  template: `
    <div class="prices-page">
      <!-- Barra de filtros -->
      <div class="card filters-card">
        <form [formGroup]="form" (ngSubmit)="onConsultar()" class="filters-form" novalidate>
          <div class="filters-fields">
            <div class="field">
              <label class="field__label" for="from">Desde</label>
              <input
                id="from"
                type="date"
                class="input"
                formControlName="from"
                data-testid="input-from"
              />
            </div>
            <div class="field">
              <label class="field__label" for="to">Hasta</label>
              <input
                id="to"
                type="date"
                class="input"
                formControlName="to"
                data-testid="input-to"
              />
            </div>
            <button
              class="btn btn--primary"
              type="submit"
              [disabled]="form.invalid || state() === 'loading'"
              data-testid="btn-consultar"
            >
              Consultar
            </button>
          </div>

          @if (form.errors?.['rangeOrder']) {
            <p class="field-error" data-testid="range-error">
              La fecha de inicio debe ser anterior o igual a la de fin.
            </p>
          } @else if (form.errors?.['maxRange']) {
            <p class="field-error" data-testid="range-error">El rango no puede superar 31 días.</p>
          }
        </form>

        @if (auth.isAdmin()) {
          <div class="ingest-area">
            <label class="field__label" for="ingest-date">Ingestar día</label>
            <div class="ingest-controls">
              <input
                id="ingest-date"
                type="date"
                class="input ingest-date-input"
                [value]="ingestDate()"
                (change)="onIngestDateChange($event)"
                data-testid="input-ingest-date"
              />
              <button
                class="btn btn--ghost"
                type="button"
                [disabled]="ingesting()"
                (click)="onIngest()"
                data-testid="btn-ingestar"
              >
                {{ ingesting() ? 'Ingestando…' : 'Ingestar' }}
              </button>
            </div>
          </div>
        }
      </div>

      <!-- Métricas -->
      @if (state() === 'loading') {
        <div class="metrics-row">
          @for (_ of [1, 2, 3]; track $index) {
            <div class="metric-card skeleton"></div>
          }
        </div>
      } @else if (summary()) {
        <div class="metrics-row">
          <div class="metric-card">
            <div class="metric-label">Precio medio</div>
            <div
              class="metric-value numeric"
              [class.value--negative]="summary()!.avg < 0"
              data-testid="price-avg"
            >
              {{ summary()!.avg | eurMwh }}
            </div>
          </div>
          <div class="metric-card">
            <div class="metric-label">Precio máximo</div>
            <div class="metric-value numeric" data-testid="price-max">
              {{ summary()!.max.value | eurMwh }}
            </div>
            <div class="metric-sub">{{ formatHourDate(summary()!.max.hour) }}</div>
          </div>
          <div class="metric-card">
            <div class="metric-label">Precio mínimo</div>
            <div
              class="metric-value numeric"
              [class.value--negative]="summary()!.min.value < 0"
              data-testid="price-min"
            >
              {{ summary()!.min.value | eurMwh }}
            </div>
            <div class="metric-sub">{{ formatHourDate(summary()!.min.hour) }}</div>
          </div>
        </div>
      }

      <!-- Área de gráfica / tabla / estados -->
      @if (state() === 'loading') {
        <div class="card chart-card skeleton"></div>
      } @else if (state() === 'empty') {
        <div class="card chart-card empty-state" data-testid="state-empty">
          <p>Sin precios para este rango.</p>
        </div>
      } @else if (state() === 'error') {
        <div class="card chart-card error-state" data-testid="state-error">
          <p class="error-msg">{{ errorMsg() }}</p>
          <button class="btn btn--ghost" type="button" (click)="onConsultar()">Reintentar</button>
        </div>
      } @else if (prices().length > 0) {
        <div class="card chart-card">
          <div class="chart-toolbar">
            <button
              class="btn btn--ghost btn--sm"
              type="button"
              [attr.aria-pressed]="view() === 'table'"
              (click)="toggleView()"
              data-testid="btn-ver-tabla"
            >
              {{ view() === 'chart' ? 'Ver como tabla' : 'Ver como gráfica' }}
            </button>
          </div>

          @if (view() === 'chart') {
            <app-price-chart [prices]="prices()" />
          } @else {
            <div class="table-wrapper">
              <table class="data-table" data-testid="price-table">
                <thead>
                  <tr>
                    <th>Fecha</th>
                    <th>Hora (Madrid)</th>
                    <th class="numeric col-right">€/MWh</th>
                  </tr>
                </thead>
                <tbody>
                  @for (p of prices(); track p.hour) {
                    <tr>
                      <td class="hora-cell">{{ formatDate(p.hour) }}</td>
                      <td class="hora-cell">{{ formatHour(p.hour) }}</td>
                      <td class="numeric col-right" [class.value--negative]="p.priceEurMwh < 0">
                        {{ p.priceEurMwh | eurMwh: false }}
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          }
        </div>
      }
    </div>
  `,
  styles: `
    .prices-page {
      padding: var(--space-6);
      display: flex;
      flex-direction: column;
      gap: var(--space-4);
      max-width: 1100px;
      margin: 0 auto;
    }

    .filters-card {
      padding: var(--space-4) var(--space-5);
      display: flex;
      align-items: flex-start;
      gap: var(--space-8);
      flex-wrap: wrap;
    }

    .filters-form {
      flex: 1;
    }

    .filters-fields {
      display: flex;
      align-items: flex-end;
      gap: var(--space-3);
      flex-wrap: wrap;
    }

    .field {
      display: flex;
      flex-direction: column;
      gap: var(--space-1);
    }

    .field__label {
      font-size: var(--text-xs);
      font-weight: 600;
      letter-spacing: 0.05em;
      text-transform: uppercase;
      color: var(--color-text-secondary);
    }

    .input {
      min-width: 140px;
    }

    .ingest-area {
      display: flex;
      flex-direction: column;
      gap: var(--space-1);
    }

    .ingest-controls {
      display: flex;
      gap: var(--space-2);
      align-items: center;
    }

    .ingest-date-input {
      min-width: 140px;
    }

    .metrics-row {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(160px, 1fr));
      gap: var(--space-4);
    }

    .hora-cell {
      white-space: nowrap;
    }

    .chart-card {
      min-height: 200px;
      /* uPlot absolutely-positioned axes can slightly exceed the card; allow it. */
      overflow: visible;
    }

    .col-right {
      text-align: right;
    }

    .chart-toolbar {
      padding: var(--space-2) var(--space-4);
      border-bottom: 1px solid var(--color-rule);
      display: flex;
      justify-content: flex-end;
    }

    .btn--sm {
      padding: var(--space-1) var(--space-3);
      font-size: var(--text-sm);
    }

    .table-wrapper {
      overflow-x: auto;
      max-height: 420px;
      overflow-y: auto;
    }

    .empty-state,
    .error-state {
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      gap: var(--space-4);
      padding: var(--space-8);
      font-size: var(--text-sm);
      color: var(--color-text-secondary);
    }

    .error-msg {
      color: var(--color-danger);
    }

    .skeleton {
      background: var(--color-rule);
      border-radius: var(--radius-md);
      animation: skeleton-pulse 1.4s ease-in-out infinite;
      min-height: 80px;
    }

    @keyframes skeleton-pulse {
      0%,
      100% {
        opacity: 1;
      }
      50% {
        opacity: 0.4;
      }
    }

    @media (prefers-reduced-motion: reduce) {
      .skeleton {
        animation: none;
      }
    }
  `,
})
export class PricesPage {
  protected readonly auth = inject(AuthService);
  private readonly svc = inject(PricesService);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(FormBuilder);

  protected readonly prices = signal<HourlyPrice[]>([]);
  protected readonly state = signal<'idle' | 'loading' | 'empty' | 'error'>('idle');
  protected readonly ingesting = signal(false);
  protected readonly view = signal<'chart' | 'table'>('chart');
  protected readonly errorMsg = signal<string>('Error al cargar los precios.');
  protected readonly summary = computed(() => computeSummary(this.prices()));

  private readonly today = toDateString(new Date());
  private readonly defaultFrom = toDateString(new Date(Date.now() - 6 * 24 * 60 * 60 * 1000));

  protected readonly ingestDate = signal(this.today);

  protected readonly form = this.fb.nonNullable.group(
    {
      from: [this.defaultFrom, Validators.required],
      to: [this.today, Validators.required],
    },
    { validators: [rangeOrderValidator, maxRangeValidator] },
  );

  constructor() {
    this.load(this.defaultFrom, this.today);
  }

  protected onConsultar(): void {
    if (this.form.invalid || this.state() === 'loading') return;
    const { from, to } = this.form.getRawValue();
    this.load(from, to);
  }

  protected onIngest(): void {
    if (this.ingesting()) return;
    const date = this.ingestDate();
    this.ingesting.set(true);
    this.svc.ingest(date).subscribe({
      next: (res) => {
        this.ingesting.set(false);
        this.toast.success(`Ingestadas ${res.hours} horas de ${res.date}.`);
        const { from, to } = this.form.getRawValue();
        if (date >= from && date <= to) {
          this.load(from, to);
        }
      },
      error: (err: unknown) => {
        this.ingesting.set(false);
        if (err instanceof HttpErrorResponse && err.status === 400) {
          this.toast.error(problemDetail(err) ?? 'Fecha de ingesta inválida.');
        }
      },
    });
  }

  protected onIngestDateChange(e: Event): void {
    this.ingestDate.set((e.target as HTMLInputElement).value);
  }

  protected toggleView(): void {
    this.view.update((v) => (v === 'chart' ? 'table' : 'chart'));
  }

  protected formatHour(iso: string): string {
    return formatMadridHour(iso);
  }

  protected formatDate(iso: string): string {
    return formatMadridDate(iso);
  }

  protected formatHourDate(iso: string): string {
    return formatMadridHourDate(iso);
  }

  private load(from: string, to: string): void {
    this.state.set('loading');
    this.svc.getPrices(from, to).subscribe({
      next: (data) => {
        this.prices.set(data);
        this.state.set(data.length > 0 ? 'idle' : 'empty');
      },
      error: (err: unknown) => {
        const msg =
          err instanceof HttpErrorResponse
            ? (problemDetail(err) ?? 'Error al cargar los precios.')
            : 'Error al cargar los precios.';
        this.errorMsg.set(msg);
        this.state.set('error');
      },
    });
  }
}
