import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  Injector,
  afterNextRender,
  computed,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { debounceTime, filter } from 'rxjs';
import { problemDetail } from '../../core/auth/problem-detail';
import { decimalsValidator } from '../../core/forms/decimal-validators';
import { applyServerErrors } from '../../core/forms/server-errors';
import { formatMadridDateTime } from '../../core/format/madrid-date-time';
import { MAX_PAGE_SIZE } from '../../core/pagination/page-limits';
import { PaginatorComponent } from '../../core/pagination/paginator.component';
import { EurMwhPipe } from '../../core/pipes/eur-mwh.pipe';
import { LIVE_REFRESH_DEBOUNCE_MS } from '../../core/sse/live-notifications.service';
import { NotificationStreamService } from '../../core/sse/notification-stream.service';
import { ToastService } from '../../core/toast/toast.service';
import { AlertsService } from './alerts.service';
import { AlertDirection, AlertNotification, PriceAlert } from './alerts.types';


// ── Helpers ───────────────────────────────────────────────────────────────────

/** ABOVE salta con precio ≥ umbral y BELOW con precio ≤ umbral (AlertEvaluator). */
export function directionLabel(direction: AlertDirection): string {
  return direction === 'ABOVE' ? 'Por encima (≥)' : 'Por debajo (≤)';
}

/**
 * Alerta que disparó el aviso: dirección + umbral si la alerta está en la búsqueda,
 * y dirección + id corto si no (p. ej. más de 100 alertas).
 */
const EUR_MWH = new EurMwhPipe();

export function describeAlert(
  n: Pick<AlertNotification, 'alertId' | 'direction'>,
  lookup: ReadonlyMap<string, PriceAlert>,
): string {
  const alert = lookup.get(n.alertId);
  const label = directionLabel(n.direction);
  if (!alert) return `${label} · alerta ${n.alertId.slice(0, 8)}`;
  return `${label} ${EUR_MWH.transform(alert.thresholdEurMwh)}`;
}

// ── Component ─────────────────────────────────────────────────────────────────

type TableState = 'loading' | 'idle' | 'empty' | 'error';
const EMPTY_PAGINATION = { page: 0, size: 20, totalPages: 0, totalElements: 0 };

@Component({
  selector: 'app-alerts-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, EurMwhPipe, PaginatorComponent],
  templateUrl: './alerts.page.html',
  styleUrl: './alerts.page.scss',
})
export class AlertsPage {
  private readonly svc = inject(AlertsService);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(FormBuilder);
  private readonly injector = inject(Injector);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly alertsHeading = viewChild<ElementRef<HTMLElement>>('alertsHeading');
  private readonly cancelButton = viewChild<ElementRef<HTMLElement>>('cancelBtn');

  private alertsSeq = 0;
  private notificationsSeq = 0;
  private lookupSeq = 0;

  protected readonly directionLabel = directionLabel;
  protected readonly formatMadridDateTime = formatMadridDateTime;

  protected readonly alerts = signal<PriceAlert[]>([]);
  protected readonly alertsPagination = signal({ ...EMPTY_PAGINATION });
  protected readonly alertsState = signal<TableState>('loading');
  protected readonly alertsError = signal<string | null>(null);

  protected readonly notifications = signal<AlertNotification[]>([]);
  protected readonly notificationsPagination = signal({ ...EMPTY_PAGINATION });
  protected readonly notificationsState = signal<TableState>('loading');
  protected readonly notificationsError = signal<string | null>(null);

  /** Alertas propias (hasta MAX_PAGE_SIZE) para mostrar qué alerta disparó cada aviso. */
  protected readonly lookup = signal<ReadonlyMap<string, PriceAlert>>(new Map());

  protected readonly saving = signal(false);
  protected readonly formError = signal<string | null>(null);
  protected readonly confirmingId = signal<string | null>(null);
  protected readonly deleting = signal(false);

  protected readonly form = this.fb.nonNullable.group({
    thresholdEurMwh: [null as unknown as number, [Validators.required, decimalsValidator()]],
    direction: ['ABOVE' as AlertDirection, Validators.required],
  });

  constructor() {
    this.loadAlerts(0);
    this.loadNotifications(0);
    this.loadLookup();

    const stream = inject(NotificationStreamService);

    // Avisos en vivo: si hay una ráfaga, el historial se refresca una vez (solo en la primera
    // página, para no sacar al usuario de la que está leyendo).
    stream.events$
      .pipe(
        filter((e) => e.type === 'alert.triggered'),
        debounceTime(LIVE_REFRESH_DEBOUNCE_MS),
        takeUntilDestroyed(),
      )
      .subscribe(() => {
        if (this.notificationsPagination().page === 0) this.loadNotifications(0, true);
      });

    // Tras una caída del stream pudo perderse algún aviso: se recarga en silencio la página que se está leyendo.
    stream.reconnected$
      .pipe(takeUntilDestroyed())
      .subscribe(() => this.loadNotifications(this.notificationsPagination().page, true));
  }

  /** Filas del historial con la alerta ya descrita; se recalcula solo si cambian avisos o búsqueda. */
  protected readonly notificationRows = computed(() =>
    this.notifications().map((n) => ({ n, alert: describeAlert(n, this.lookup()) })),
  );

  // ── Alta ──────────────────────────────────────────────────────────────────

  protected onCreate(): void {
    if (this.saving()) return;
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving.set(true);
    this.formError.set(null);

    const raw = this.form.getRawValue();
    this.svc
      .create({ thresholdEurMwh: Number(raw.thresholdEurMwh), direction: raw.direction })
      .subscribe({
        next: () => {
          this.saving.set(false);
          this.toast.success('Alerta creada.');
          this.form.reset({ thresholdEurMwh: null as unknown as number, direction: 'ABOVE' });
          this.loadAlerts(0);
          this.loadLookup();
        },
        error: (err: unknown) => {
          this.saving.set(false);
          // 401/403/5xx/red: los gestiona el interceptor. 400 y 409: aquí.
          if (err instanceof HttpErrorResponse && err.status === 400) {
            this.formError.set(applyServerErrors(this.form, err));
            this.form.markAllAsTouched();
          } else if (err instanceof HttpErrorResponse && err.status === 409) {
            // Máximo de alertas por usuario: el servidor explica que hay que borrar alguna.
            this.formError.set(problemDetail(err) ?? 'Has alcanzado el máximo de alertas.');
          }
        },
      });
  }

  // ── Borrado con confirmación inline ───────────────────────────────────────

  protected askDelete(id: string): void {
    this.confirmingId.set(id);
    afterNextRender(() => this.cancelButton()?.nativeElement.focus(), { injector: this.injector });
  }

  protected cancelDelete(): void {
    const id = this.confirmingId();
    if (!id) return;
    this.confirmingId.set(null);
    this.focusAfterRender(`[data-delete-id="${id}"]`);
  }

  protected confirmDelete(id: string): void {
    if (this.deleting()) return;
    this.deleting.set(true);

    this.svc.delete(id).subscribe({
      next: () => {
        this.deleting.set(false);
        this.confirmingId.set(null);
        this.toast.success('Alerta borrada.');
        this.afterDelete();
      },
      error: (err: unknown) => {
        this.deleting.set(false);
        this.confirmingId.set(null);
        if (err instanceof HttpErrorResponse && err.status === 404) {
          this.toast.error(problemDetail(err) ?? 'La alerta ya no existe.');
          this.afterDelete();
        } else {
          this.focusAfterRender(`[data-delete-id="${id}"]`);
        }
      },
    });
  }

  /** Recarga alertas (una página atrás si se vació la actual), avisos y búsqueda; el foco vuelve al título. */
  private afterDelete(): void {
    const { page } = this.alertsPagination();
    const target = this.alerts().length === 1 && page > 0 ? page - 1 : page;
    this.loadAlerts(target, () =>
      afterNextRender(() => this.alertsHeading()?.nativeElement.focus(), {
        injector: this.injector,
      }),
    );
    this.loadNotifications(0);
    this.loadLookup();
  }

  private focusAfterRender(selector: string): void {
    afterNextRender(() => this.host.nativeElement.querySelector<HTMLElement>(selector)?.focus(), {
      injector: this.injector,
    });
  }

  // ── Paginación y reintento ────────────────────────────────────────────────

  protected goToAlertsPage(page: number): void {
    this.loadAlerts(page);
  }

  protected changeAlertsSize(size: number): void {
    this.alertsPagination.update((p) => ({ ...p, size }));
    this.loadAlerts(0);
  }

  protected goToNotificationsPage(page: number): void {
    this.loadNotifications(page);
  }

  protected changeNotificationsSize(size: number): void {
    this.notificationsPagination.update((p) => ({ ...p, size }));
    this.loadNotifications(0);
  }

  // ── Carga ─────────────────────────────────────────────────────────────────

  /** `onSettled` se ejecuta al terminar la carga, con éxito o con error. */
  private loadAlerts(page: number, onSettled?: () => void): void {
    const seq = ++this.alertsSeq;
    this.alertsState.set('loading');
    this.svc.list(page, this.alertsPagination().size).subscribe({
      next: (data) => {
        if (seq !== this.alertsSeq) return;
        this.alerts.set(data.content);
        this.alertsPagination.set({
          page: data.page,
          size: data.size,
          totalPages: data.totalPages,
          totalElements: data.totalElements,
        });
        this.alertsState.set(data.content.length > 0 ? 'idle' : 'empty');
        onSettled?.();
      },
      error: (err: unknown) => {
        if (seq !== this.alertsSeq) return;
        this.alertsError.set(this.errorMessage(err, 'Error al cargar las alertas.'));
        this.alertsState.set('error');
        onSettled?.();
      },
    });
  }

  /** `silent`: recarga en segundo plano, sin sustituir la tabla por el esqueleto. */
  private loadNotifications(page: number, silent = false): void {
    const seq = ++this.notificationsSeq;
    if (!silent || this.notificationsState() === 'error') this.notificationsState.set('loading');
    this.svc.notifications(page, this.notificationsPagination().size).subscribe({
      next: (data) => {
        if (seq !== this.notificationsSeq) return;
        this.notifications.set(data.content);
        this.notificationsPagination.set({
          page: data.page,
          size: data.size,
          totalPages: data.totalPages,
          totalElements: data.totalElements,
        });
        this.notificationsState.set(data.content.length > 0 ? 'idle' : 'empty');
      },
      error: (err: unknown) => {
        if (seq !== this.notificationsSeq) return;
        this.notificationsError.set(this.errorMessage(err, 'Error al cargar los avisos.'));
        this.notificationsState.set('error');
      },
    });
  }

  /** Solo para la columna «Alerta»; si falla, se usa el respaldo (dirección + id corto). */
  private loadLookup(): void {
    const seq = ++this.lookupSeq;
    this.svc.list(0, MAX_PAGE_SIZE).subscribe({
      next: (data) => {
        if (seq === this.lookupSeq) this.lookup.set(new Map(data.content.map((a) => [a.id, a])));
      },
      error: () => undefined,
    });
  }

  protected retryAlerts(): void {
    this.loadAlerts(this.alertsPagination().page);
  }

  protected retryNotifications(): void {
    this.loadNotifications(this.notificationsPagination().page);
  }

  private errorMessage(err: unknown, fallback: string): string {
    return err instanceof HttpErrorResponse ? (problemDetail(err) ?? fallback) : fallback;
  }
}
