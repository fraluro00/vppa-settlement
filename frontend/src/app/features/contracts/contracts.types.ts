export type PpaType = 'VIRTUAL' | 'PAY_AS_PRODUCED';
export type Technology = 'SOLAR' | 'WIND';

export interface Contract {
  id: string;
  counterparty: string;
  type: PpaType;
  technology: Technology;
  fixedPriceEurMwh: number;
  capacityMw: number;
  startDate: string;
  endDate: string | null;
}

export interface ContractPage {
  content: Contract[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface ContractPayload {
  counterparty: string;
  type: PpaType;
  technology: Technology;
  fixedPriceEurMwh: number;
  capacityMw: number;
  startDate: string;
  endDate: string | null;
}
