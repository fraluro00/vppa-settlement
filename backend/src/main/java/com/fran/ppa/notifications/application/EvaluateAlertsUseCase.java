package com.fran.ppa.notifications.application;

import com.fran.ppa.notifications.domain.AlertDirection;
import com.fran.ppa.notifications.domain.AlertEvaluator;
import com.fran.ppa.notifications.domain.AlertNotification;
import com.fran.ppa.shared.events.PriceIngested;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class EvaluateAlertsUseCase {

    private final AlertRepository alertRepository;
    private final AlertNotificationRepository notificationRepository;
    private final NotificationPublisher notificationPublisher;
    private final AlertEvaluator evaluator;

    public EvaluateAlertsUseCase(AlertRepository alertRepository,
                                  AlertNotificationRepository notificationRepository,
                                  NotificationPublisher notificationPublisher,
                                  AlertEvaluator evaluator) {
        this.alertRepository = alertRepository;
        this.notificationRepository = notificationRepository;
        this.notificationPublisher = notificationPublisher;
        this.evaluator = evaluator;
    }

    @Transactional
    public void evaluate(PriceIngested event) {
        var activeAlerts = alertRepository.findAllActive();
        if (activeAlerts.isEmpty()) return;

        var candidates = new ArrayList<AlertNotification>();
        for (var hp : event.prices()) {
            var triggered = evaluator.evaluate(hp.priceEurMwh(), activeAlerts);
            for (var alert : triggered) {
                candidates.add(new AlertNotification(
                        UUID.randomUUID(), alert.id(), alert.owner(),
                        hp.hour(), hp.priceEurMwh(), alert.direction()));
            }
        }

        var inserted = notificationRepository.insertIgnoring(candidates);
        if (inserted.isEmpty()) return;

        Map<UUID, List<AlertNotification>> byAlert = inserted.stream()
                .collect(Collectors.groupingBy(AlertNotification::alertId));

        for (var entry : byAlert.entrySet()) {
            var notifications = entry.getValue();
            var first = notifications.get(0);
            var alert = activeAlerts.stream()
                    .filter(a -> a.id().equals(entry.getKey()))
                    .findFirst().orElseThrow();

            var peakPrice = peakPrice(notifications, alert.direction());
            var payload = new AlertTriggeredPayload(
                    alert.id(), alert.direction(), alert.thresholdEurMwh(),
                    notifications.size(),
                    notifications.stream().map(AlertNotification::hour).min(OffsetDateTime::compareTo).orElse(first.hour()),
                    peakPrice);

            notificationPublisher.notify(alert.owner(), payload);
        }
    }

    private static BigDecimal peakPrice(List<AlertNotification> notifications, AlertDirection direction) {
        return notifications.stream()
                .map(AlertNotification::priceEurMwh)
                .reduce(direction == AlertDirection.ABOVE ? BigDecimal::max : BigDecimal::min)
                .orElseThrow();
    }
}
