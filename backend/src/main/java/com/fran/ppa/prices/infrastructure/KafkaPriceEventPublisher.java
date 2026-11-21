package com.fran.ppa.prices.infrastructure;

import com.fran.ppa.prices.application.PriceEventPublisher;
import com.fran.ppa.shared.events.PriceIngested;
import com.fran.ppa.shared.events.Topics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class KafkaPriceEventPublisher implements PriceEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaPriceEventPublisher.class);

    private final ApplicationEventPublisher spring;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    public KafkaPriceEventPublisher(ApplicationEventPublisher spring,
                                    KafkaTemplate<String, Object> kafkaTemplate) {
        this.spring = spring;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Override
    public void publish(PriceIngested event) {
        spring.publishEvent(event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void on(PriceIngested event) {
        kafkaTemplate.send(Topics.PRICES_INGESTED, event.date().toString(), event)
                .whenComplete((res, ex) -> {
                    if (ex != null) {
                        log.error("Error publicando eventId={} topic={}", event.eventId(), Topics.PRICES_INGESTED, ex);
                    }
                });
    }
}
