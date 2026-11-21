package com.fran.ppa.notifications.infrastructure;

import com.fran.ppa.notifications.application.AlertTriggeredPayload;
import com.fran.ppa.notifications.application.NotificationPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class SseNotificationPublisher implements NotificationPublisher {

    private static final Logger log = LoggerFactory.getLogger(SseNotificationPublisher.class);

    private final ApplicationEventPublisher spring;
    private final NotificationStreamController streamController;

    public SseNotificationPublisher(ApplicationEventPublisher spring,
                                     NotificationStreamController streamController) {
        this.spring = spring;
        this.streamController = streamController;
    }

    @Override
    public void notify(String owner, AlertTriggeredPayload payload) {
        spring.publishEvent(new AlertNotificationEvent(owner, payload));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void on(AlertNotificationEvent event) {
        try {
            streamController.broadcast("alert.triggered", event.payload(), event.owner());
        } catch (Exception e) {
            log.error("Error broadcasting SSE para owner={}", event.owner(), e);
        }
    }
}
