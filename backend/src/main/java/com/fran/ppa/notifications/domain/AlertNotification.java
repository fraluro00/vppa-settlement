package com.fran.ppa.notifications.domain;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AlertNotification(
        UUID id,
        UUID alertId,
        String owner,
        OffsetDateTime hour,
        BigDecimal priceEurMwh,
        AlertDirection direction) {}
