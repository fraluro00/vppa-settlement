package com.fran.ppa.prices.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Descarga a diario los precios de REE, los guarda y publica un PriceIngested por hora
 * en el topic market.prices.ingested.
 */
@Component
public class PriceIngestionJob {

    private static final Logger log = LoggerFactory.getLogger(PriceIngestionJob.class);

    @Scheduled(cron = "${app.ingestion.cron}", zone = "Europe/Madrid")
    public void ingestTomorrowPrices() {
        // TODO (días 3-5): ReeClient -> repositorio -> KafkaTemplate.
        log.info("Ingesta de precios pendiente de implementar");
    }
}
