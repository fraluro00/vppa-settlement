package com.fran.ppa.settlement.domain;

import java.math.BigDecimal;

/** Datos de una hora para liquidar: precio de mercado y energía producida. */
public record HourlySettlementInput(BigDecimal spotPriceEurMwh, BigDecimal energyMwh) {
}
