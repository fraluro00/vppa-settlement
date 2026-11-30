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

export interface SettlementPage {
  content: Settlement[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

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
