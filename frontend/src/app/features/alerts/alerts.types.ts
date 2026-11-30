export type AlertDirection = 'ABOVE' | 'BELOW';

export interface PriceAlert {
  id: string;
  owner: string;
  thresholdEurMwh: number;
  direction: AlertDirection;
  active: boolean;
}

export interface AlertNotification {
  id: string;
  alertId: string;
  hour: string;
  priceEurMwh: number;
  direction: AlertDirection;
}

export interface AlertPayload {
  thresholdEurMwh: number;
  direction: AlertDirection;
}
