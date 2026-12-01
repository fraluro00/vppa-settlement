/** Alerta que se ha disparado con la última ingesta de precios (evento `alert.triggered`). */
export interface AlertTriggeredEvent {
  alertId: string;
  direction: 'ABOVE' | 'BELOW';
  thresholdEurMwh: number;
  triggeredHours: number;
  firstHour: string;
  peakPrice: number;
}

/** Liquidación calculada (evento `settlement`, solo llega a ADMIN). */
export interface SettlementEvent {
  settlementId: string;
  contractId: string;
  period: string;
  amountEur: number;
  totalEnergyMwh: number;
  hoursSettled: number;
  expectedHours: number;
}

export type StreamEvent =
  | { type: 'alert.triggered'; payload: AlertTriggeredEvent }
  | { type: 'settlement'; payload: SettlementEvent };

export type StreamEventType = StreamEvent['type'];
