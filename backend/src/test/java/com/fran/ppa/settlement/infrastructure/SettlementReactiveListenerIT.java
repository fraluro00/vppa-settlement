package com.fran.ppa.settlement.infrastructure;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.fran.ppa.shared.events.PriceIngested;
import com.fran.ppa.shared.events.Topics;
import com.fran.ppa.shared.kafka.AbstractKafkaIT;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;

class SettlementReactiveListenerIT extends AbstractKafkaIT {

    @Autowired KafkaTemplate<String, Object> kafkaTemplate;
    @Autowired JdbcTemplate jdbc;

    // Test 1: marzo 2025 (CET = +01:00), un solo contrato vigente ese mes
    @Test
    void ingestaDisparaLiquidacionDelMes() {
        var contractId = insertContract(LocalDate.of(2025, 3, 1), LocalDate.of(2025, 3, 31));
        var date = LocalDate.of(2025, 3, 15);
        var offset = ZoneOffset.ofHours(1); // CET
        insertHourlyPrices(date, offset);

        kafkaTemplate.send(Topics.PRICES_INGESTED, date.toString(),
                new PriceIngested(UUID.randomUUID(), "PriceIngested", 1,
                        OffsetDateTime.now(), date, buildHourPrices(date, offset)));

        await().atMost(15, SECONDS).untilAsserted(() -> {
            var hoursSettled = jdbc.queryForObject(
                    "SELECT hours_settled FROM settlement WHERE contract_id = ? AND period = '2025-03'",
                    Integer.class, contractId);
            assertThat(hoursSettled).isEqualTo(24);
        });
    }

    // Test 2: abril 2025 (CEST = +02:00), idempotencia con dos eventos iguales
    @Test
    void reprocesarMismoEventoNoDuplica() {
        var contractId = insertContract(LocalDate.of(2025, 4, 1), LocalDate.of(2025, 4, 30));
        var date = LocalDate.of(2025, 4, 10);
        var offset = ZoneOffset.ofHours(2); // CEST
        insertHourlyPrices(date, offset);

        var event = new PriceIngested(UUID.randomUUID(), "PriceIngested", 1,
                OffsetDateTime.now(), date, buildHourPrices(date, offset));

        kafkaTemplate.send(Topics.PRICES_INGESTED, date.toString(), event);
        kafkaTemplate.send(Topics.PRICES_INGESTED, date.toString(), event);

        await().atMost(15, SECONDS).untilAsserted(() ->
                assertThat(countSettlements(contractId)).isEqualTo(1L));
        await().during(2, SECONDS).atMost(3, SECONDS).untilAsserted(() ->
                assertThat(countSettlements(contractId)).isEqualTo(1L));
    }

    private UUID insertContract(LocalDate startDate, LocalDate endDate) {
        var id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO ppa_contract (id, counterparty, type, technology, fixed_price_eur_mwh, capacity_mw, start_date, end_date)
                VALUES (?, 'Acme Reactive IT', 'VIRTUAL', 'SOLAR', ?, ?, ?, ?)
                """, id, new BigDecimal("50.00"), new BigDecimal("10.00"), startDate, endDate);
        return id;
    }

    private void insertHourlyPrices(LocalDate date, ZoneOffset offset) {
        for (int h = 0; h < 24; h++) {
            var hour = date.atStartOfDay().atOffset(offset).plusHours(h);
            jdbc.update("INSERT INTO hourly_price (hour, price_eur_mwh) VALUES (?, ?) ON CONFLICT DO NOTHING",
                    Timestamp.from(hour.toInstant()), new BigDecimal("45.00"));
        }
    }

    private List<PriceIngested.HourPrice> buildHourPrices(LocalDate date, ZoneOffset offset) {
        return IntStream.range(0, 24)
                .mapToObj(h -> new PriceIngested.HourPrice(
                        date.atStartOfDay().atOffset(offset).plusHours(h),
                        new BigDecimal("45.00")))
                .toList();
    }

    private long countSettlements(UUID contractId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM settlement WHERE contract_id = ?",
                Long.class, contractId);
    }
}
