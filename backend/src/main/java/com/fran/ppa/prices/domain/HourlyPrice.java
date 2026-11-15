package com.fran.ppa.prices.domain;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Precio del mercado diario para una hora concreta, en EUR/MWh. */
public record HourlyPrice(OffsetDateTime hour, BigDecimal priceEurMwh) {
}
