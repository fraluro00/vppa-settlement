package com.fran.ppa.notifications.application;

import com.fran.ppa.notifications.domain.AlertDirection;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AlertTriggeredPayload(
        UUID alertId,
        AlertDirection direction,
        BigDecimal thresholdEurMwh,
        int triggeredHours,
        OffsetDateTime firstHour,
        BigDecimal peakPrice) {}
