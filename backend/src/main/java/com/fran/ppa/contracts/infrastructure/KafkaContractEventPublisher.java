package com.fran.ppa.contracts.infrastructure;

import com.fran.ppa.contracts.application.ContractEventPublisher;
import com.fran.ppa.shared.events.ContractCreated;
import com.fran.ppa.shared.events.ContractUpdated;
import com.fran.ppa.shared.events.Topics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class KafkaContractEventPublisher implements ContractEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaContractEventPublisher.class);

    private final ApplicationEventPublisher spring;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    public KafkaContractEventPublisher(ApplicationEventPublisher spring,
                                       KafkaTemplate<String, Object> kafkaTemplate) {
        this.spring = spring;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Override
    public void publish(ContractCreated event) {
        spring.publishEvent(event);
    }

    @Override
    public void publish(ContractUpdated event) {
        spring.publishEvent(event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void on(ContractCreated event) {
        kafkaTemplate.send(Topics.CONTRACTS_EVENTS, event.contractId().toString(), event)
                .whenComplete((res, ex) -> {
                    if (ex != null) {
                        log.error("Error publicando eventId={} topic={}", event.eventId(), Topics.CONTRACTS_EVENTS, ex);
                    }
                });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void on(ContractUpdated event) {
        kafkaTemplate.send(Topics.CONTRACTS_EVENTS, event.contractId().toString(), event)
                .whenComplete((res, ex) -> {
                    if (ex != null) {
                        log.error("Error publicando eventId={} topic={}", event.eventId(), Topics.CONTRACTS_EVENTS, ex);
                    }
                });
    }
}
