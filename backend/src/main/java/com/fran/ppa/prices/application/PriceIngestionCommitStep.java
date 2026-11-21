package com.fran.ppa.prices.application;

import com.fran.ppa.prices.domain.HourlyPrice;
import com.fran.ppa.shared.events.PriceIngested;
import com.fran.ppa.shared.events.PriceIngested.HourPrice;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persiste los precios y publica el evento en la misma transacción.
 * Separado de IngestDailyPricesUseCase para que @Transactional funcione
 * a través del proxy de Spring (auto-invocación no es interceptada).
 */
@Component
public class PriceIngestionCommitStep {

    private final HourlyPriceRepository repository;
    private final PriceEventPublisher publisher;
    private final Clock clock;

    public PriceIngestionCommitStep(HourlyPriceRepository repository,
                                    PriceEventPublisher publisher,
                                    Clock clock) {
        this.repository = repository;
        this.publisher = publisher;
        this.clock = clock;
    }

    @Transactional
    public void commit(LocalDate day, List<HourlyPrice> prices) {
        repository.saveAll(prices);
        publisher.publish(buildEvent(day, prices));
    }

    private PriceIngested buildEvent(LocalDate day, List<HourlyPrice> prices) {
        List<HourPrice> hourPrices = prices.stream()
                .map(p -> new HourPrice(p.hour(), p.priceEurMwh()))
                .toList();
        return new PriceIngested(
                UUID.randomUUID(),
                "PriceIngested",
                1,
                OffsetDateTime.now(clock),
                day,
                hourPrices);
    }
}
