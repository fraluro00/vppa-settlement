package com.fran.ppa.settlement.infrastructure;

import com.fran.ppa.settlement.application.NoSettlementPricesException;
import com.fran.ppa.settlement.application.RunSettlementUseCase;
import com.fran.ppa.shared.events.PriceIngested;
import com.fran.ppa.shared.events.Topics;
import java.time.YearMonth;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
class SettlementPriceIngestedListener {

    private static final Logger log = LoggerFactory.getLogger(SettlementPriceIngestedListener.class);

    private final RunSettlementUseCase runSettlementUseCase;

    SettlementPriceIngestedListener(RunSettlementUseCase runSettlementUseCase) {
        this.runSettlementUseCase = runSettlementUseCase;
    }

    @KafkaListener(topics = Topics.PRICES_INGESTED, groupId = "settlement-reactive",
                   containerFactory = "priceIngestedListenerContainerFactory")
    public void onPriceIngested(PriceIngested event) {
        log.debug("Re-liquidando mes {} por ingesta de {}", YearMonth.from(event.date()), event.date());
        try {
            runSettlementUseCase.run(YearMonth.from(event.date()));
        } catch (NoSettlementPricesException e) {
            log.warn("No hay precios para el mes de {}, salto re-liquidación", event.date());
        }
    }
}
