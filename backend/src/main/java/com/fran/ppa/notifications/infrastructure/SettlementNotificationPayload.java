package com.fran.ppa.notifications.infrastructure;

import java.math.BigDecimal;
import java.util.UUID;

record SettlementNotificationPayload(
        UUID settlementId,
        UUID contractId,
        String period,
        BigDecimal amountEur,
        BigDecimal totalEnergyMwh,
        int hoursSettled,
        int expectedHours) {}
