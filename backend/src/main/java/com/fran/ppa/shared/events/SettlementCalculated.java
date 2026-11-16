package com.fran.ppa.shared.events;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record SettlementCalculated(
        UUID eventId,
        String eventType,
        int version,
        OffsetDateTime occurredAt,
        UUID settlementId,
        UUID contractId,
        String period,
        BigDecimal amountEur,
        BigDecimal totalEnergyMwh,
        int hoursSettled,
        int expectedHours) {}
