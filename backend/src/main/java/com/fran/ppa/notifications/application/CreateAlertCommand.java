package com.fran.ppa.notifications.application;

import com.fran.ppa.notifications.domain.AlertDirection;
import java.math.BigDecimal;

public record CreateAlertCommand(
        String owner,
        BigDecimal thresholdEurMwh,
        AlertDirection direction) {}
