package com.fran.ppa.settlement.domain;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Precio spot de mercado para una hora concreta, tal como lo consume el módulo de liquidación. */
public record SpotHourlyPrice(OffsetDateTime hour, BigDecimal priceEurMwh) {}
