package com.fran.ppa.prices.infrastructure;

import static org.assertj.core.api.Assertions.assertThatNoException;

import com.fran.ppa.prices.application.HourlyPriceRepository;
import com.fran.ppa.prices.application.IngestDailyPricesUseCase;
import com.fran.ppa.prices.application.PriceEventPublisher;
import com.fran.ppa.prices.application.PriceIngestionCommitStep;
import com.fran.ppa.prices.application.PriceSource;
import com.fran.ppa.prices.domain.HourlyPrice;
import com.fran.ppa.prices.domain.PriceSourceUnavailableException;
import com.fran.ppa.shared.events.PriceIngested;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class PriceIngestionJobTest {

    private static final Clock RELOJ = Clock.fixed(
            Instant.parse("2026-11-10T13:30:00Z"), ZoneId.of("Europe/Madrid"));

    @Test
    void noPropagarExcepcionCuandoRedEstaCaida() {
        var alwaysFails = new PriceSource() {
            @Override
            public List<HourlyPrice> fetchDayAheadPrices(LocalDate day) {
                throw new PriceSourceUnavailableException("sin conexión");
            }
        };
        var commitStep = new PriceIngestionCommitStep(new NoOpRepository(), new NoOpPublisher(), RELOJ);
        var useCase = new IngestDailyPricesUseCase(alwaysFails, commitStep, Duration.ZERO);
        var job = new PriceIngestionJob(useCase, RELOJ);

        assertThatNoException().isThrownBy(job::ingestTomorrowPrices);
    }

    // ── Dobles de prueba ──────────────────────────────────────────────────────

    static class NoOpRepository implements HourlyPriceRepository {
        @Override public void save(HourlyPrice price) {}
        @Override public void saveAll(List<HourlyPrice> prices) {}
        @Override public List<HourlyPrice> findInRange(OffsetDateTime f, OffsetDateTime t) {
            return Collections.emptyList();
        }
    }

    static class NoOpPublisher implements PriceEventPublisher {
        @Override public void publish(PriceIngested event) {}
    }
}
