package com.fran.ppa.notifications.infrastructure;

import com.fran.ppa.notifications.application.EvaluateAlertsUseCase;
import com.fran.ppa.shared.events.PriceIngested;
import com.fran.ppa.shared.events.Topics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class PriceIngestedKafkaListener {

    private static final Logger log = LoggerFactory.getLogger(PriceIngestedKafkaListener.class);

    private final EvaluateAlertsUseCase evaluateAlertsUseCase;

    public PriceIngestedKafkaListener(EvaluateAlertsUseCase evaluateAlertsUseCase) {
        this.evaluateAlertsUseCase = evaluateAlertsUseCase;
    }

    @KafkaListener(topics = Topics.PRICES_INGESTED, groupId = "notifications-alerts",
                   containerFactory = "priceIngestedListenerContainerFactory")
    public void onPriceIngested(PriceIngested event) {
        log.debug("Recibido PriceIngested date={}", event.date());
        evaluateAlertsUseCase.evaluate(event);
    }
}
