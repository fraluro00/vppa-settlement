package com.fran.ppa.notifications.infrastructure;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.fran.ppa.notifications.application.AlertTriggeredPayload;
import com.fran.ppa.notifications.application.NotificationPublisher;
import com.fran.ppa.notifications.domain.AlertDirection;
import com.fran.ppa.shared.kafka.AbstractKafkaIT;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

class SseNotificationPublisherIT extends AbstractKafkaIT {

    @MockitoBean NotificationStreamController notificationStreamController;

    @Autowired NotificationPublisher notificationPublisher;
    @Autowired TransactionTemplate txTemplate;

    private static AlertTriggeredPayload payload() {
        return new AlertTriggeredPayload(
                UUID.randomUUID(), AlertDirection.ABOVE, new BigDecimal("50.00"),
                1, OffsetDateTime.parse("2026-11-01T10:00:00+01:00"), new BigDecimal("60.00"));
    }

    @Test
    void rollbackNoLlamaBroadcast() {
        var owner = "viewer";

        assertThatThrownBy(() -> txTemplate.executeWithoutResult(status -> {
            notificationPublisher.notify(owner, payload());
            throw new RuntimeException("boom intencional");
        })).hasMessage("boom intencional");

        verify(notificationStreamController, never()).broadcast(any(), any(), any());
    }

    @Test
    void commitLlamaBroadcast() {
        var owner = "viewer";
        var p = payload();

        txTemplate.executeWithoutResult(status ->
                notificationPublisher.notify(owner, p));

        verify(notificationStreamController).broadcast(eq("alert.triggered"), eq(p), eq(owner));
    }
}
