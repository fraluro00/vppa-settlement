package com.fran.ppa.prices.infrastructure;

import com.fran.ppa.prices.application.IngestDailyPricesUseCase;
import com.fran.ppa.prices.domain.PriceSourceUnavailableException;
import java.time.Clock;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Adaptador de entrada (scheduler) que dispara la ingesta diaria de precios.
 * El cron se lanza a las 14:30 hora Madrid; OMIE ya habrá publicado los precios del día siguiente.
 * Los fallos definitivos de REE se absorben aquí para no tumbar la app.
 */
@Component
public class PriceIngestionJob {

    private static final Logger log = LoggerFactory.getLogger(PriceIngestionJob.class);

    private final IngestDailyPricesUseCase useCase;
    private final Clock clock;

    public PriceIngestionJob(IngestDailyPricesUseCase useCase, Clock clock) {
        this.useCase = useCase;
        this.clock = clock;
    }

    @Scheduled(cron = "${app.ingestion.cron}", zone = "Europe/Madrid")
    public void ingestTomorrowPrices() {
        try {
            useCase.ingestFor(LocalDate.now(clock).plusDays(1));
        } catch (PriceSourceUnavailableException e) {
            log.error("Ingesta fallida tras todos los intentos; se reintentará mañana", e);
        }
    }
}
