package com.fran.ppa.prices.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fran.ppa.prices.domain.HourlyPrice;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class FindPricesUseCaseTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final LocalDate BASE = LocalDate.of(2026, 11, 10);

    private static HourlyPrice precio(int hora) {
        return new HourlyPrice(
                BASE.atTime(hora, 0).atZone(MADRID).toOffsetDateTime(),
                new BigDecimal("100.00"));
    }

    @Test
    void devuelvePreciosParaUnDia() {
        var precios = Collections.nCopies(24, precio(0));
        var repo = new StubRepository(precios);

        var result = new FindPricesUseCase(repo).find(BASE, BASE);

        assertThat(result).hasSize(24);
    }

    @Test
    void devuelvePreciosParaRangoDe31Dias() {
        var repo = new StubRepository(List.of());
        var from = BASE;
        var to = BASE.plusDays(30); // diferencia 30 = 31 días inclusive

        // No debe lanzar
        new FindPricesUseCase(repo).find(from, to);
    }

    @Test
    void lanzaExcepcionCuando32Dias() {
        var repo = new StubRepository(List.of());
        var from = BASE;
        var to = BASE.plusDays(31); // diferencia 31 = 32 días

        assertThatThrownBy(() -> new FindPricesUseCase(repo).find(from, to))
                .isInstanceOf(InvalidDateRangeException.class);
    }

    @Test
    void lanzaExcepcionCuandoToEsAnteriorAFrom() {
        var repo = new StubRepository(List.of());

        assertThatThrownBy(() -> new FindPricesUseCase(repo).find(BASE, BASE.minusDays(1)))
                .isInstanceOf(InvalidDateRangeException.class);
    }

    @Test
    void usaIntervaloSemiabierto() {
        var repo = new StubRepository(List.of());
        var from = BASE;
        var to = BASE.plusDays(1);

        new FindPricesUseCase(repo).find(from, to);

        var expectedStart = from.atStartOfDay(MADRID).toOffsetDateTime();
        var expectedEnd = to.plusDays(1).atStartOfDay(MADRID).toOffsetDateTime();
        assertThat(repo.capturedFrom).isEqualTo(expectedStart);
        assertThat(repo.capturedTo).isEqualTo(expectedEnd);
    }

    // ── Doble de prueba ───────────────────────────────────────────────────────

    static class StubRepository implements HourlyPriceRepository {
        private final List<HourlyPrice> result;
        OffsetDateTime capturedFrom;
        OffsetDateTime capturedTo;

        StubRepository(List<HourlyPrice> result) {
            this.result = result;
        }

        @Override public void save(HourlyPrice price) {}
        @Override public void saveAll(List<HourlyPrice> prices) {}

        @Override
        public List<HourlyPrice> findInRange(OffsetDateTime from, OffsetDateTime to) {
            this.capturedFrom = from;
            this.capturedTo = to;
            return result;
        }
    }
}
