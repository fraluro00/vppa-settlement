package com.fran.ppa.shared.events;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record PriceIngested(
        UUID eventId,
        String eventType,
        int version,
        OffsetDateTime occurredAt,
        LocalDate date,
        List<HourPrice> prices
) {
    public PriceIngested {
        prices = List.copyOf(prices);
    }

    public record HourPrice(OffsetDateTime hour, BigDecimal priceEurMwh) {}
}
