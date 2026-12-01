import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { debounceTime, filter } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { problemDetail } from '../../core/auth/problem-detail';
import { EurPipe } from '../../core/pipes/eur.pipe';
import { LIVE_REFRESH_DEBOUNCE_MS } from '../../core/sse/live-notifications.service';
import { NotificationStreamService } from '../../core/sse/notification-stream.service';
import { MAX_PAGE_SIZE } from '../../core/pagination/page-limits';
import { PaginatorComponent } from '../../core/pagination/paginator.component';
import { MwhPipe } from '../../core/pipes/mwh.pipe';
import { ContractsService } from '../contracts/contracts.service';
import { Contract } from '../contracts/contracts.types';
import { SettlementsService } from './settlements.service';
import { RunResult, Settlement } from './settlements.types';

// ── Helpers ───────────────────────────────────────────────────────────────────

const MONTH_FMT = new Intl.DateTimeFormat('es-ES', { month: 'long' });

/** Month names in es-ES, index 0 = enero. */
export const MONTH_NAMES: readonly string[] = Array.from({ length: 12 }, (_, i) =>
  MONTH_FMT.format(new Date(2000, i, 1)),
);

/** `complete` manda; las horas solo alimentan el texto de detalle («600 de 744 horas»). */
export function completeness(
  s: Pick<Settlement, 'complete' | 'hoursSettled' | 'expectedHours'>,
): { complete: boolean; label: string; detail: string } {
  return {
    complete: s.complete,
    label: s.complete ? 'Completa' : 'Parcial',
    detail: `${s.hoursSettled} de ${s.expectedHours} horas`,
  };
}

/** "2026-10" → "Octubre 2026". */
export function formatPeriod(period: string): string {
  const [y, m] = period.split('-');
  const name = MONTH_NAMES[Number(m) - 1];
  return name ? `${name.charAt(0).toLocaleUpperCase('es-ES')}${name.slice(1)} ${y}` : period;
}

/** Month is 1-based. True when (year, month) is after the current calendar month. */
export function isFutureMonth(year: number, month: number, today: Date): boolean {
  return year > today.getFullYear() || (year === today.getFullYear() && month > today.getMonth() + 1);
}

/** Month is 1-based. */
export function buildPeriod(year: number, month: number): string {
  return `${year}-${String(month).padStart(2, '0')}`;
}

/** Previous calendar month relative to `today` (month is 1-based). */
export function defaultPeriod(today: Date): { year: number; month: number } {
  const month = today.getMonth(); // 0-based current → 1-based previous
  return month === 0
    ? { year: today.getFullYear() - 1, month: 12 }
    : { year: today.getFullYear(), month };
}

/** Current year and the two before it, newest first. */
export function yearOptions(today: Date): number[] {
  const y = today.getFullYear();
  return [y, y - 1, y - 2];
}

// ── Component ─────────────────────────────────────────────────────────────────

type PageState = 'loading' | 'idle' | 'empty' | 'no-contracts' | 'error';

@Component({
  selector: 'app-settlements-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [EurPipe, MwhPipe, PaginatorComponent],
  templateUrl: './settlements.page.html',
  styleUrl: './settlements.page.scss',
})
export class SettlementsPage {
  protected readonly auth = inject(AuthService);
  private readonly contractsSvc = inject(ContractsService);
  private readonly svc = inject(SettlementsService);

  private readonly today = new Date();
  private readonly initialPeriod = defaultPeriod(this.today);
  private loadSeq = 0;

  protected readonly months = MONTH_NAMES;
  protected readonly years = yearOptions(this.today);
  protected readonly formatPeriod = formatPeriod;
  protected readonly isFutureMonth = (month: number) =>
    isFutureMonth(this.runYear(), month, this.today);
  protected readonly completeness = completeness;

  protected readonly contracts = signal<Contract[]>([]);
  protected readonly selectedContractId = signal<string | null>(null);
  protected readonly selectedContract = computed(
    () => this.contracts().find((c) => c.id === this.selectedContractId()) ?? null,
  );
  protected readonly settlements = signal<Settlement[]>([]);
  protected readonly pagination = signal({ page: 0, size: 20, totalPages: 0, totalElements: 0 });
  protected readonly state = signal<PageState>('loading');
  protected readonly errorMsg = signal<string | null>(null);

  protected readonly runMonth = signal(this.initialPeriod.month);
  protected readonly runYear = signal(this.initialPeriod.year);
  protected readonly running = signal(false);
  protected readonly runResult = signal<RunResult | null>(null);
  protected readonly runError = signal<string | null>(null);

  constructor() {
    this.loadContracts();

    const stream = inject(NotificationStreamService);

    // Liquidación calculada en segundo plano (llega solo a ADMIN): si es del contrato abierto, se
    // refresca la página actual sin sustituir la tabla por el esqueleto.
    stream.events$
      .pipe(
        filter((e) => e.type === 'settlement' && e.payload.contractId === this.selectedContractId()),
        debounceTime(LIVE_REFRESH_DEBOUNCE_MS),
        takeUntilDestroyed(),
      )
      .subscribe(() => this.load(this.pagination().page, true));

    // Tras una caída del stream pudo perderse alguna liquidación: se recarga en silencio la página actual.
    stream.reconnected$
      .pipe(takeUntilDestroyed())
      .subscribe(() => this.load(this.pagination().page, true));
  }

  protected selectContract(event: Event): void {
    this.selectedContractId.set((event.target as HTMLSelectElement).value);
    this.load(0);
  }

  protected changePageSize(size: number): void {
    this.pagination.update((p) => ({ ...p, size }));
    this.load(0);
  }

  protected goToPage(page: number): void {
    this.load(page);
  }

  protected setRunMonth(event: Event): void {
    this.runMonth.set(Number((event.target as HTMLSelectElement).value));
  }

  protected setRunYear(event: Event): void {
    this.runYear.set(Number((event.target as HTMLSelectElement).value));
    // Al pasar al año en curso, un mes que aún no ha llegado se sustituye por el actual.
    if (isFutureMonth(this.runYear(), this.runMonth(), this.today)) {
      this.runMonth.set(this.today.getMonth() + 1);
    }
  }

  protected retry(): void {
    if (this.selectedContractId()) this.load(this.pagination().page);
    else this.loadContracts();
  }

  protected dismissRun(): void {
    this.runResult.set(null);
    this.runError.set(null);
  }

  protected contractName(id: string): string {
    return this.contracts().find((c) => c.id === id)?.counterparty ?? id.slice(0, 8);
  }

  protected onRun(): void {
    if (this.running()) return;
    this.running.set(true);
    this.runResult.set(null);
    this.runError.set(null);

    this.svc.run(buildPeriod(this.runYear(), this.runMonth())).subscribe({
      next: (result) => {
        this.running.set(false);
        this.runResult.set(result);
        const id = this.selectedContractId();
        if (id && result.settled.some((s) => s.contractId === id)) {
          this.load(this.pagination().page);
        }
      },
      error: (err: unknown) => {
        this.running.set(false);
        if (!(err instanceof HttpErrorResponse)) return;
        // 401/403/5xx/red: los gestiona el interceptor. 400/409: aquí.
        if (err.status === 409) {
          this.runError.set(
            problemDetail(err) ??
              'No hay precios cargados para ese mes. Liquida cuando se hayan ingestado.',
          );
        } else if (err.status === 400) {
          this.runError.set(problemDetail(err) ?? 'Periodo inválido.');
        }
      },
    });
  }

  private loadContracts(): void {
    this.state.set('loading');
    this.contractsSvc.list(0, MAX_PAGE_SIZE).subscribe({
      next: (data) => {
        this.contracts.set(data.content);
        const first = data.content[0];
        if (!first) {
          this.state.set('no-contracts');
          return;
        }
        this.selectedContractId.set(first.id);
        this.load(0);
      },
      error: (err: unknown) => this.fail(err, 'Error al cargar los contratos.'),
    });
  }

  /** `silent`: recarga en segundo plano, sin sustituir la tabla por el esqueleto. */
  private load(page: number, silent = false): void {
    const contractId = this.selectedContractId();
    if (!contractId) return;
    const seq = ++this.loadSeq;
    if (!silent || this.state() === 'error') this.state.set('loading');
    this.svc.list(contractId, page, this.pagination().size).subscribe({
      next: (data) => {
        if (seq !== this.loadSeq) return;
        this.settlements.set(data.content);
        this.pagination.set({
          page: data.page,
          size: data.size,
          totalPages: data.totalPages,
          totalElements: data.totalElements,
        });
        this.state.set(data.content.length > 0 ? 'idle' : 'empty');
      },
      error: (err: unknown) => {
        if (seq === this.loadSeq) this.fail(err, 'Error al cargar las liquidaciones.');
      },
    });
  }

  private fail(err: unknown, fallback: string): void {
    this.errorMsg.set(
      err instanceof HttpErrorResponse ? (problemDetail(err) ?? fallback) : fallback,
    );
    this.state.set('error');
  }
}
