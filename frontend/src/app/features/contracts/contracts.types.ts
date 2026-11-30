import { Page } from '../../core/api/page';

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

export type ContractPage = Page<Contract>;

export interface ContractPayload {
  counterparty: string;
  type: PpaType;
  technology: Technology;
  fixedPriceEurMwh: number;
  capacityMw: number;
  startDate: string;
  endDate: string | null;
}
