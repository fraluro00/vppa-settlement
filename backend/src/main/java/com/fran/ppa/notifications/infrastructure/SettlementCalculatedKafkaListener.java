package com.fran.ppa.notifications.infrastructure;

import com.fran.ppa.shared.events.SettlementCalculated;
import com.fran.ppa.shared.events.Topics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
class SettlementCalculatedKafkaListener {

    private static final Logger log = LoggerFactory.getLogger(SettlementCalculatedKafkaListener.class);

    private final NotificationStreamController streamController;

    SettlementCalculatedKafkaListener(NotificationStreamController streamController) {
        this.streamController = streamController;
    }

    @KafkaListener(topics = Topics.SETTLEMENT_CALCULATED, groupId = "notifications-settlement",
                   containerFactory = "settlementCalculatedListenerContainerFactory")
    public void onSettlementCalculated(SettlementCalculated event) {
        log.debug("Aviso de liquidación contractId={} periodo={}", event.contractId(), event.period());
        streamController.broadcastToRole("settlement",
                new SettlementNotificationPayload(
                        event.settlementId(), event.contractId(), event.period(),
                        event.amountEur(), event.totalEnergyMwh(),
                        event.hoursSettled(), event.expectedHours()),
                "ROLE_ADMIN");
    }
}
