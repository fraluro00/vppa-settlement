package com.fran.ppa.settlement.domain;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Energía generada en una hora concreta, en MWh. */
public record HourlyProduction(OffsetDateTime hour, BigDecimal energyMwh) {}
