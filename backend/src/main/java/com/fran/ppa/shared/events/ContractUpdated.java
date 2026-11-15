package com.fran.ppa.shared.events;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ContractUpdated(
        UUID eventId,
        String eventType,
        int version,
        OffsetDateTime occurredAt,
        UUID contractId,
        String counterparty,
        String type,
        String technology,
        BigDecimal fixedPriceEurMwh,
        BigDecimal capacityMw,
        LocalDate startDate,
        LocalDate endDate) {}
