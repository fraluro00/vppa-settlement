package com.fran.ppa.notifications.infrastructure;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.fran.ppa.shared.events.PriceIngested;
import com.fran.ppa.shared.events.Topics;
import com.fran.ppa.shared.kafka.AbstractKafkaIT;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;

class PriceIngestedListenerIT extends AbstractKafkaIT {

    @Autowired KafkaTemplate<String, Object> kafkaTemplate;
    @Autowired JdbcTemplate jdbc;

    @Test
    void mensajeValidoInsertaNotificacion() {
        var alertId = insertAlert("ABOVE", "50.00");
        var date = LocalDate.of(2026, 1, 15);
        var hour = OffsetDateTime.parse("2026-01-15T10:00:00+01:00");

        kafkaTemplate.send(Topics.PRICES_INGESTED, date.toString(),
                new PriceIngested(UUID.randomUUID(), "PriceIngested", 1,
                        OffsetDateTime.now(), date,
                        List.of(new PriceIngested.HourPrice(hour, new BigDecimal("60.00")))));

        await().atMost(15, SECONDS).untilAsserted(() -> {
            var count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM alert_notification WHERE alert_id = ?",
                    Long.class, alertId);
            assertThat(count).isEqualTo(1L);
        });
    }

    @Test
    void reprocesarMismoEventoNoInsertaDuplicados() {
        var alertId = insertAlert("ABOVE", "50.00");
        var date = LocalDate.of(2026, 1, 16);
        var hour = OffsetDateTime.parse("2026-01-16T10:00:00+01:00");
        var event = new PriceIngested(UUID.randomUUID(), "PriceIngested", 1,
                OffsetDateTime.now(), date,
                List.of(new PriceIngested.HourPrice(hour, new BigDecimal("60.00"))));

        kafkaTemplate.send(Topics.PRICES_INGESTED, date.toString(), event);
        kafkaTemplate.send(Topics.PRICES_INGESTED, date.toString(), event);

        await().atMost(15, SECONDS).untilAsserted(() -> {
            var count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM alert_notification WHERE alert_id = ?",
                    Long.class, alertId);
            assertThat(count).isEqualTo(1L);
        });
    }

    @Test
    void mensajeInvalidoNoBloqueaConsumer() {
        var alertId = insertAlert("ABOVE", "50.00");
        var date = LocalDate.of(2026, 1, 17);
        var hour = OffsetDateTime.parse("2026-01-17T10:00:00+01:00");

        kafkaTemplate.send(Topics.PRICES_INGESTED, "invalid", "not-valid-json");

        kafkaTemplate.send(Topics.PRICES_INGESTED, date.toString(),
                new PriceIngested(UUID.randomUUID(), "PriceIngested", 1,
                        OffsetDateTime.now(), date,
                        List.of(new PriceIngested.HourPrice(hour, new BigDecimal("60.00")))));

        await().atMost(15, SECONDS).untilAsserted(() -> {
            var count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM alert_notification WHERE alert_id = ?",
                    Long.class, alertId);
            assertThat(count).isEqualTo(1L);
        });
    }

    private UUID insertAlert(String direction, String threshold) {
        var id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO price_alert (id, owner, threshold_eur_mwh, direction, active)
                VALUES (?, 'viewer', ?, ?, true)
                """, id, new BigDecimal(threshold), direction);
        return id;
    }
}
