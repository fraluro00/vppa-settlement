import { Page } from '../../core/api/page';

export interface Settlement {
  id: string;
  contractId: string;
  period: string;
  amountEur: number;
  totalEnergyMwh: number;
  hoursSettled: number;
  expectedHours: number;
  complete: boolean;
}

export type SettlementPage = Page<Settlement>;

export interface SettledItem {
  contractId: string;
  amountEur: number;
  totalEnergyMwh: number;
  hoursSettled: number;
  expectedHours: number;
  complete: boolean;
}

export interface SkippedItem {
  contractId: string;
  reason: string;
}

export interface RunResult {
  period: string;
  settled: SettledItem[];
  skipped: SkippedItem[];
}
