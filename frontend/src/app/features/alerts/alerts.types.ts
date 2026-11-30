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

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface AlertPayload {
  thresholdEurMwh: number;
  direction: AlertDirection;
}
