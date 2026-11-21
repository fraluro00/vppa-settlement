package com.fran.ppa.settlement.infrastructure;

import com.fran.ppa.settlement.application.SettlementEventPublisher;
import com.fran.ppa.shared.events.SettlementCalculated;
import com.fran.ppa.shared.events.Topics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class KafkaSettlementEventPublisher implements SettlementEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaSettlementEventPublisher.class);

    private final ApplicationEventPublisher spring;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    public KafkaSettlementEventPublisher(ApplicationEventPublisher spring,
                                         KafkaTemplate<String, Object> kafkaTemplate) {
        this.spring = spring;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Override
    public void publish(SettlementCalculated event) {
        spring.publishEvent(event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void on(SettlementCalculated event) {
        kafkaTemplate.send(Topics.SETTLEMENT_CALCULATED, event.contractId().toString(), event)
                .whenComplete((res, ex) -> {
                    if (ex != null) {
                        log.error("Error publicando eventId={} topic={}", event.eventId(), Topics.SETTLEMENT_CALCULATED, ex);
                    }
                });
    }
}
