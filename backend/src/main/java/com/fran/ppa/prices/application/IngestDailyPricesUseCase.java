package com.fran.ppa.prices.application;

import com.fran.ppa.prices.domain.HourlyPrice;
import com.fran.ppa.prices.domain.PriceSourceUnavailableException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Orquesta la ingesta diaria: descarga precios de REE, los persiste y publica un PriceIngested.
 * Reintenta la descarga hasta 3 veces (4 intentos en total) con backoff exponencial.
 * Los fallos de persistencia o publicación no se reintentan; propagan al scheduler.
 * La descarga queda fuera de la transacción; solo el commit (saveAll + publish) va en @Transactional.
 */
@Component
public class IngestDailyPricesUseCase {

    private static final Logger log = LoggerFactory.getLogger(IngestDailyPricesUseCase.class);
    private static final int MAX_ATTEMPTS = 4;

    private final PriceSource priceSource;
    private final PriceIngestionCommitStep commitStep;
    private final Duration backoff;

    public IngestDailyPricesUseCase(PriceSource priceSource,
                                    PriceIngestionCommitStep commitStep,
                                    @Value("${app.ingestion.retry-backoff:2s}") Duration backoff) {
        this.priceSource = priceSource;
        this.commitStep = commitStep;
        this.backoff = backoff;
    }

    public int ingestFor(LocalDate day) {
        List<HourlyPrice> prices = fetchWithRetries(day);
        commitStep.commit(day, prices);
        return prices.size();
    }

    private List<HourlyPrice> fetchWithRetries(LocalDate day) {
        PriceSourceUnavailableException last =
                new PriceSourceUnavailableException("Fuente no disponible para " + day);
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return priceSource.fetchDayAheadPrices(day);
            } catch (PriceSourceUnavailableException e) {
                log.warn("Intento {}/{} fallido para {}: {}", attempt, MAX_ATTEMPTS, day, e.getMessage());
                last = e;
                if (attempt < MAX_ATTEMPTS) {
                    sleep(backoffFor(attempt, backoff));
                }
            }
        }
        throw last;
    }

    private void sleep(Duration duration) {
        if (duration.isZero()) {
            return;
        }
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static Duration backoffFor(int attemptNumber, Duration base) {
        return base.multipliedBy(1L << (attemptNumber - 1));
    }
}
