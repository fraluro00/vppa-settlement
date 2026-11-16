package com.fran.ppa.settlement.domain;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Energía generada en una hora concreta, en MWh. */
public record HourlyProduction(OffsetDateTime hour, BigDecimal energyMwh) {
    public HourlyProduction {
        if (hour == null) throw new IllegalArgumentException("hour no puede ser nulo");
        if (energyMwh == null) throw new IllegalArgumentException("energyMwh no puede ser nulo");
        if (energyMwh.signum() < 0) throw new IllegalArgumentException("energyMwh no puede ser negativo");
    }
}
