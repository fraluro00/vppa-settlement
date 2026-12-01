import {
  DestroyRef,
  EnvironmentProviders,
  inject,
  Injectable,
  provideAppInitializer,
} from '@angular/core';
import { EurMwhPipe } from '../pipes/eur-mwh.pipe';
import { ToastService } from '../toast/toast.service';
import { AlertTriggeredEvent, SettlementEvent } from './notification-events';
import { NotificationStreamService } from './notification-stream.service';

/** Los avisos que llegan dentro de esta ventana (desde el primero) se juntan en un solo toast. */
export const GROUP_WINDOW_MS = 1_000;

/** Las pantallas esperan a que acabe una ráfaga de eventos antes de recargar sus datos. */
export const LIVE_REFRESH_DEBOUNCE_MS = 500;

const EUR_MWH = new EurMwhPipe();

/** Convierte los eventos del stream en toasts, agrupando las ráfagas (una ingesta dispara muchas alertas a la vez). */
@Injectable({ providedIn: 'root' })
export class LiveNotificationsService {
  private readonly toast = inject(ToastService);

  private alerts: AlertTriggeredEvent[] = [];
  private settlements: SettlementEvent[] = [];
  private alertsTimer: ReturnType<typeof setTimeout> | undefined;
  private settlementsTimer: ReturnType<typeof setTimeout> | undefined;

  constructor() {
    const stream = inject(NotificationStreamService);
    const subscription = stream.events$.subscribe((event) => {
      if (event.type === 'alert.triggered') {
        this.alerts.push(event.payload);
        this.alertsTimer ??= setTimeout(() => this.flushAlerts(), GROUP_WINDOW_MS);
      } else {
        this.settlements.push(event.payload);
        this.settlementsTimer ??= setTimeout(() => this.flushSettlements(), GROUP_WINDOW_MS);
      }
    });
    inject(DestroyRef).onDestroy(() => {
      subscription.unsubscribe();
      clearTimeout(this.alertsTimer);
      clearTimeout(this.settlementsTimer);
    });
  }

  private flushAlerts(): void {
    this.alertsTimer = undefined;
    const batch = this.alerts.splice(0);
    if (batch.length === 0) return;

    // peakPrice es el precio más alto en las alertas ABOVE y el más bajo en las BELOW.
    const highs = batch.filter((a) => a.direction === 'ABOVE').map((a) => a.peakPrice);
    const lows = batch.filter((a) => a.direction === 'BELOW').map((a) => a.peakPrice);
    const parts = [`${batch.length} ${batch.length === 1 ? 'alerta disparada' : 'alertas disparadas'}`];
    if (highs.length > 0) parts.push(`pico ${EUR_MWH.transform(Math.max(...highs))}`);
    if (lows.length > 0) parts.push(`mínimo ${EUR_MWH.transform(Math.min(...lows))}`);
    this.toast.warning(parts.join(' · '));
  }

  private flushSettlements(): void {
    this.settlementsTimer = undefined;
    const n = this.settlements.splice(0).length;
    if (n === 0) return;
    this.toast.info(`${n} ${n === 1 ? 'contrato liquidado' : 'contratos liquidados'}`);
  }
}

/** Instancia LiveNotificationsService al arrancar la app para que empiece a convertir los avisos en toasts. */
export function provideLiveNotifications(): EnvironmentProviders {
  return provideAppInitializer(() => {
    inject(LiveNotificationsService);
  });
}
