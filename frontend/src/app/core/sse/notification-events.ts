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

const isString = (v: unknown): v is string => typeof v === 'string' && v.length > 0;
const isNumber = (v: unknown): v is number => typeof v === 'number' && Number.isFinite(v);
const isRecord = (v: unknown): v is Record<string, unknown> => typeof v === 'object' && v !== null;

/** Comprueba que el payload de un evento `alert.triggered` tiene los campos que la interfaz va a mostrar. */
export function isAlertTriggeredEvent(v: unknown): v is AlertTriggeredEvent {
  return (
    isRecord(v) &&
    isString(v['alertId']) &&
    (v['direction'] === 'ABOVE' || v['direction'] === 'BELOW') &&
    isNumber(v['thresholdEurMwh']) &&
    isNumber(v['triggeredHours']) &&
    isString(v['firstHour']) &&
    isNumber(v['peakPrice'])
  );
}

/** Comprueba que el payload de un evento `settlement` tiene los campos que la interfaz va a usar. */
export function isSettlementEvent(v: unknown): v is SettlementEvent {
  return (
    isRecord(v) &&
    isString(v['settlementId']) &&
    isString(v['contractId']) &&
    isString(v['period']) &&
    isNumber(v['amountEur']) &&
    isNumber(v['totalEnergyMwh']) &&
    isNumber(v['hoursSettled']) &&
    isNumber(v['expectedHours'])
  );
}
