package com.fran.ppa.settlement.domain;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.UUID;

public record Settlement(
        UUID id,
        UUID contractId,
        YearMonth period,
        BigDecimal amountEur,
        BigDecimal totalEnergyMwh,
        int hoursSettled,
        int expectedHours,
        OffsetDateTime calculatedAt) {

    public boolean complete() {
        return hoursSettled == expectedHours;
    }
}
