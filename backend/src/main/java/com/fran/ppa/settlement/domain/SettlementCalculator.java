package com.fran.ppa.settlement.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/**
 * Liquidación de un PPA financiero: L = Σ (P_fijo − P_spot,h) × E_h.
 * Si L es positiva, el comprador paga al productor; si es negativa, al revés.
 */
public final class SettlementCalculator {

    public BigDecimal settle(BigDecimal fixedPriceEurMwh, List<HourlySettlementInput> hours) {
        Objects.requireNonNull(fixedPriceEurMwh, "fixedPriceEurMwh");
        Objects.requireNonNull(hours, "hours");
        return hours.stream()
                .map(h -> fixedPriceEurMwh.subtract(h.spotPriceEurMwh()).multiply(h.energyMwh()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_EVEN);
    }
}
