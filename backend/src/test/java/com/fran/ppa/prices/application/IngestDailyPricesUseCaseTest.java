package com.fran.ppa.prices.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fran.ppa.prices.domain.HourlyPrice;
import com.fran.ppa.prices.domain.PriceSourceUnavailableException;
import com.fran.ppa.shared.events.PriceIngested;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class IngestDailyPricesUseCaseTest {

    private static final LocalDate DIA = LocalDate.of(2026, 11, 11);
    private static final Clock RELOJ = Clock.fixed(
            Instant.parse("2026-11-10T13:30:00Z"), ZoneId.of("Europe/Madrid"));
    private static final Duration SIN_ESPERA = Duration.ZERO;

    private static HourlyPrice precio(int hora) {
        return new HourlyPrice(
                OffsetDateTime.parse("2026-11-11T" + String.format("%02d", hora) + ":00:00+01:00"),
                new BigDecimal("100.00"));
    }

    private static IngestDailyPricesUseCase useCase(FakePriceSource source,
                                                     RecordingRepository repo,
                                                     RecordingPublisher publisher) {
        var commitStep = new PriceIngestionCommitStep(repo, publisher, RELOJ);
        return new IngestDailyPricesUseCase(source, commitStep, SIN_ESPERA);
    }

    @Test
    void guardaYPublicaUnEventoConTodosLosPreciosEnElCaminoFeliz() {
        var precios = List.of(precio(0), precio(1), precio(2));
        var source = new FakePriceSource(precios, 0);
        var repo = new RecordingRepository();
        var publisher = new RecordingPublisher();

        useCase(source, repo, publisher).ingestFor(DIA);

        assertThat(repo.savedPrices).isEqualTo(precios);
        assertThat(publisher.events).hasSize(1);
        var evento = publisher.events.get(0);
        assertThat(evento.date()).isEqualTo(DIA);
        assertThat(evento.prices()).hasSize(3);
        assertThat(evento.prices().get(0).hour()).isEqualTo(precios.get(0).hour());
        assertThat(evento.prices().get(0).priceEurMwh()).isEqualByComparingTo("100.00");
    }

    @Test
    void publicaEventoConMetadatosObligatorios() {
        var source = new FakePriceSource(List.of(precio(0)), 0);
        var publisher = new RecordingPublisher();

        useCase(source, new RecordingRepository(), publisher).ingestFor(DIA);

        var evento = publisher.events.get(0);
        assertThat(evento.eventId()).isNotNull();
        assertThat(evento.eventType()).isEqualTo("PriceIngested");
        assertThat(evento.version()).isEqualTo(1);
        assertThat(evento.occurredAt()).isEqualTo(OffsetDateTime.now(RELOJ));
    }

    @Test
    void lanzaExcepcionTrasLosCheatroIntentosFallidos() {
        var source = new FakePriceSource(List.of(), 999);
        var useCase = new IngestDailyPricesUseCase(source,
                new PriceIngestionCommitStep(new RecordingRepository(), new RecordingPublisher(), RELOJ),
                SIN_ESPERA);

        assertThatThrownBy(() -> useCase.ingestFor(DIA))
                .isInstanceOf(PriceSourceUnavailableException.class);
        assertThat(source.callCount).isEqualTo(4);
    }

    @Test
    void tieneExitoEnElCuartoIntento() {
        var precios = List.of(precio(0));
        var source = new FakePriceSource(precios, 3);
        var repo = new RecordingRepository();
        var publisher = new RecordingPublisher();

        useCase(source, repo, publisher).ingestFor(DIA);

        assertThat(source.callCount).isEqualTo(4);
        assertThat(repo.savedPrices).isEqualTo(precios);
        assertThat(publisher.events).hasSize(1);
    }

    @Test
    void noPublicaSiLaPersistenciaFalla() {
        var source = new FakePriceSource(List.of(precio(0)), 0);
        var repo = new RecordingRepository();
        repo.throwOnSave = true;
        var publisher = new RecordingPublisher();

        assertThatThrownBy(() -> useCase(source, repo, publisher).ingestFor(DIA))
                .isInstanceOf(RuntimeException.class);
        assertThat(publisher.events).isEmpty();
    }

    @Test
    void backoffExponencialDuplicaLaEsperaEnCadaReintento() {
        var base = Duration.ofSeconds(2);
        assertThat(IngestDailyPricesUseCase.backoffFor(1, base)).isEqualTo(Duration.ofSeconds(2));
        assertThat(IngestDailyPricesUseCase.backoffFor(2, base)).isEqualTo(Duration.ofSeconds(4));
        assertThat(IngestDailyPricesUseCase.backoffFor(3, base)).isEqualTo(Duration.ofSeconds(8));
    }

    // ── Dobles de prueba ───────────────────────────────────────────────────────

    static class FakePriceSource implements PriceSource {
        private final List<HourlyPrice> prices;
        private final int failTimes;
        int callCount;

        FakePriceSource(List<HourlyPrice> prices, int failTimes) {
            this.prices = prices;
            this.failTimes = failTimes;
        }

        @Override
        public List<HourlyPrice> fetchDayAheadPrices(LocalDate day) {
            callCount++;
            if (callCount <= failTimes) {
                throw new PriceSourceUnavailableException("fallo simulado intento " + callCount);
            }
            return prices;
        }
    }

    static class RecordingRepository implements HourlyPriceRepository {
        List<HourlyPrice> savedPrices;
        boolean throwOnSave;

        @Override public void save(HourlyPrice price) {}
        @Override public List<HourlyPrice> findInRange(OffsetDateTime f, OffsetDateTime t) {
            return Collections.emptyList();
        }

        @Override
        public void saveAll(List<HourlyPrice> prices) {
            if (throwOnSave) {
                throw new RuntimeException("fallo de persistencia simulado");
            }
            this.savedPrices = prices;
        }
    }

    static class RecordingPublisher implements PriceEventPublisher {
        final List<PriceIngested> events = new ArrayList<>();

        @Override
        public void publish(PriceIngested event) {
            events.add(event);
        }
    }
}
