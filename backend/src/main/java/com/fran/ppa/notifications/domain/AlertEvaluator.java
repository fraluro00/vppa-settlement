package com.fran.ppa.notifications.domain;

import java.math.BigDecimal;
import java.util.List;

/**
 * Evalúa qué alertas activas se disparan para un precio horario.
 * ABOVE: salta cuando price >= threshold.
 * BELOW: salta cuando price <= threshold.
 * Las alertas inactivas nunca saltan.
 */
public class AlertEvaluator {

    public List<PriceAlert> evaluate(BigDecimal price, List<PriceAlert> alerts) {
        return alerts.stream()
                .filter(PriceAlert::active)
                .filter(a -> triggers(a, price))
                .toList();
    }

    private boolean triggers(PriceAlert alert, BigDecimal price) {
        int cmp = price.compareTo(alert.thresholdEurMwh());
        return switch (alert.direction()) {
            case ABOVE -> cmp >= 0;
            case BELOW -> cmp <= 0;
        };
    }
}
