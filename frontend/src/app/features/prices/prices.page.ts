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
import {
  formatMadridDate,
  formatMadridHour,
  formatMadridHourDate,
} from '../../core/format/madrid-date-time';
import { PricesService } from './prices.service';
import { EurMwhPipe } from '../../core/pipes/eur-mwh.pipe';
import { PriceChartComponent } from './price-chart.component';
import { computeSummary } from './price-math';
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
  templateUrl: './prices.page.html',
  styleUrl: './prices.page.scss',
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
        // Sort defensively; backend guarantees order but the table must also be ordered.
        const sorted = [...data].sort(
          (a, b) => new Date(a.hour).getTime() - new Date(b.hour).getTime(),
        );
        this.prices.set(sorted);
        this.state.set(sorted.length > 0 ? 'idle' : 'empty');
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
