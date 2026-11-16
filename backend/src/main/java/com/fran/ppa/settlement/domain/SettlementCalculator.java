package com.fran.ppa.settlement.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/**
 * Liquidación de un PPA.
 * VIRTUAL: L = Σ (P_fijo − P_spot,h) × E_h
 * PAY_AS_PRODUCED: L = Σ P_fijo × E_h
 * El redondeo HALF_EVEN a 2 decimales se aplica solo al total, nunca hora a hora.
 */
public final class SettlementCalculator {

    public BigDecimal settle(SettlementType type, BigDecimal fixedPriceEurMwh,
                             List<HourlySettlementInput> hours) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(fixedPriceEurMwh, "fixedPriceEurMwh");
        Objects.requireNonNull(hours, "hours");
        return switch (type) {
            case VIRTUAL -> hours.stream()
                    .map(h -> fixedPriceEurMwh.subtract(h.spotPriceEurMwh()).multiply(h.energyMwh()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_EVEN);
            case PAY_AS_PRODUCED -> hours.stream()
                    .map(h -> fixedPriceEurMwh.multiply(h.energyMwh()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_EVEN);
        };
    }
}
