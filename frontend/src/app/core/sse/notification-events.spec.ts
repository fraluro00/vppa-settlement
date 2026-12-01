import { describe, expect, it } from 'vitest';
import { isAlertTriggeredEvent, isSettlementEvent } from './notification-events';

const ALERT = {
  alertId: 'a1',
  direction: 'ABOVE',
  thresholdEurMwh: 150,
  triggeredHours: 3,
  firstHour: '2025-01-15T10:00:00+01:00',
  peakPrice: 282.34,
};

const SETTLEMENT = {
  settlementId: 's1',
  contractId: 'c1',
  period: '2025-01',
  amountEur: -1234.5,
  totalEnergyMwh: 404,
  hoursSettled: 192,
  expectedHours: 744,
};

describe('isAlertTriggeredEvent', () => {
  it('acepta un payload completo', () => {
    expect(isAlertTriggeredEvent(ALERT)).toBe(true);
    expect(isAlertTriggeredEvent({ ...ALERT, direction: 'BELOW' })).toBe(true);
  });

  it('acepta precios negativos y cero', () => {
    expect(isAlertTriggeredEvent({ ...ALERT, peakPrice: -3.5, thresholdEurMwh: 0 })).toBe(true);
  });

  it.each(['alertId', 'direction', 'thresholdEurMwh', 'triggeredHours', 'firstHour', 'peakPrice'])(
    'rechaza un payload sin %s',
    (field) => {
      const { [field]: _removed, ...rest } = ALERT as Record<string, unknown>;
      expect(isAlertTriggeredEvent(rest)).toBe(false);
    },
  );

  it('rechaza tipos equivocados y valores fuera de rango', () => {
    expect(isAlertTriggeredEvent({ ...ALERT, peakPrice: '282,34' })).toBe(false);
    expect(isAlertTriggeredEvent({ ...ALERT, peakPrice: null })).toBe(false);
    expect(isAlertTriggeredEvent({ ...ALERT, peakPrice: Number.NaN })).toBe(false);
    expect(isAlertTriggeredEvent({ ...ALERT, peakPrice: Infinity })).toBe(false);
    expect(isAlertTriggeredEvent({ ...ALERT, direction: 'SIDEWAYS' })).toBe(false);
    expect(isAlertTriggeredEvent({ ...ALERT, alertId: '' })).toBe(false);
    expect(isAlertTriggeredEvent({ ...ALERT, firstHour: 20 })).toBe(false);
  });

  it('rechaza lo que no es un objeto', () => {
    for (const value of [null, undefined, 'texto', 42, true]) {
      expect(isAlertTriggeredEvent(value)).toBe(false);
    }
  });

  it('un evento de liquidación no pasa por evento de alerta', () => {
    expect(isAlertTriggeredEvent(SETTLEMENT)).toBe(false);
  });
});

describe('isSettlementEvent', () => {
  it('acepta un payload completo, con importes negativos', () => {
    expect(isSettlementEvent(SETTLEMENT)).toBe(true);
    expect(isSettlementEvent({ ...SETTLEMENT, amountEur: 0, totalEnergyMwh: 0, hoursSettled: 0 })).toBe(
      true,
    );
  });

  it.each([
    'settlementId',
    'contractId',
    'period',
    'amountEur',
    'totalEnergyMwh',
    'hoursSettled',
    'expectedHours',
  ])('rechaza un payload sin %s', (field) => {
    const { [field]: _removed, ...rest } = SETTLEMENT as Record<string, unknown>;
    expect(isSettlementEvent(rest)).toBe(false);
  });

  it('rechaza tipos equivocados y lo que no es un objeto', () => {
    expect(isSettlementEvent({ ...SETTLEMENT, amountEur: '10' })).toBe(false);
    expect(isSettlementEvent({ ...SETTLEMENT, hoursSettled: Number.NaN })).toBe(false);
    expect(isSettlementEvent({ ...SETTLEMENT, contractId: 7 })).toBe(false);
    expect(isSettlementEvent(null)).toBe(false);
    expect(isSettlementEvent([])).toBe(false);
  });

  it('un evento de alerta no pasa por evento de liquidación', () => {
    expect(isSettlementEvent(ALERT)).toBe(false);
  });
});
