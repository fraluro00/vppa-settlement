package com.fran.ppa.prices.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fran.ppa.prices.domain.HourlyPrice;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest
@Testcontainers
@AutoConfigureTestDatabase(replace = Replace.NONE)
@Import(HourlyPriceJpaAdapter.class)
class HourlyPricePersistenceTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    @Autowired
    HourlyPriceJpaAdapter adapter;

    @Autowired
    HourlyPriceJpaRepository jpa;

    private static final OffsetDateTime HOUR = OffsetDateTime.parse("2026-01-15T10:00:00+01:00");

    @Test
    void guardaUnaFilaCuandoLaHoraEsNueva() {
        adapter.save(new HourlyPrice(HOUR, new BigDecimal("50.00")));

        var rows = jpa.findAll();
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getHour()).isAtSameInstantAs(HOUR);
        assertThat(rows.get(0).getPriceEurMwh()).isEqualByComparingTo("50.00");
    }

    @Test
    void actualizaElPrecioCuandoLaHoraYaExiste() {
        adapter.save(new HourlyPrice(HOUR, new BigDecimal("50.00")));
        adapter.save(new HourlyPrice(HOUR, new BigDecimal("65.00")));

        assertThat(jpa.count()).isOne();
        assertThat(jpa.findAll().get(0).getPriceEurMwh()).isEqualByComparingTo("65.00");
    }

    @Test
    void conservaElSourcePorDefectoREE() {
        adapter.save(new HourlyPrice(HOUR, new BigDecimal("50.00")));

        assertThat(jpa.findAll().get(0).getSource()).isEqualTo("REE");
    }

    @Test
    void guardarDosVecesLaMismaListaDe24HorasDeja24Filas() {
        List<HourlyPrice> dia = IntStream.range(0, 24)
                .mapToObj(h -> new HourlyPrice(HOUR.plusHours(h), new BigDecimal("40.00")))
                .toList();

        adapter.saveAll(dia);
        adapter.saveAll(dia);

        assertThat(jpa.count()).isEqualTo(24);
    }

    @Test
    void recuperaPreciosEnIntervaloSemiabierto() {
        var h00 = OffsetDateTime.parse("2026-11-10T00:00:00+01:00");
        var h12 = OffsetDateTime.parse("2026-11-10T12:00:00+01:00");
        var h23 = OffsetDateTime.parse("2026-11-10T23:00:00+01:00");
        adapter.save(new HourlyPrice(h00, new BigDecimal("50.00")));
        adapter.save(new HourlyPrice(h12, new BigDecimal("60.00")));
        adapter.save(new HourlyPrice(h23, new BigDecimal("70.00")));

        // [00:00, 23:00) → incluye 00:00 y 12:00, excluye 23:00
        var result = adapter.findInRange(h00, h23);

        assertThat(result).hasSize(2);
        assertThat(result).anySatisfy(p -> assertThat(p.hour()).isAtSameInstantAs(h00));
        assertThat(result).anySatisfy(p -> assertThat(p.hour()).isAtSameInstantAs(h12));
    }

    @Test
    void devuelvePreciosOrdenadosPorHoraAscendente() {
        var base = OffsetDateTime.parse("2026-11-15T00:00:00+01:00");
        // Insertar en orden inverso (23 → 0)
        for (int h = 23; h >= 0; h--) {
            adapter.save(new HourlyPrice(base.plusHours(h), new BigDecimal(String.valueOf(h))));
        }

        var result = adapter.findInRange(base, base.plusHours(24));

        assertThat(result).hasSize(24);
        for (int i = 0; i < result.size() - 1; i++) {
            assertThat(result.get(i).hour()).isBefore(result.get(i + 1).hour());
        }
    }
}
