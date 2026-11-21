package com.fran.ppa.prices.infrastructure;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.fran.ppa.prices.application.PriceEventPublisher;
import com.fran.ppa.prices.application.PriceIngestionCommitStep;
import com.fran.ppa.prices.domain.HourlyPrice;
import com.fran.ppa.shared.events.PriceIngested;
import com.fran.ppa.shared.events.Topics;
import com.fran.ppa.shared.kafka.AbstractKafkaIT;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

class KafkaPriceEventPublisherIT extends AbstractKafkaIT {

    @Autowired PriceIngestionCommitStep commitStep;
    @Autowired PriceEventPublisher priceEventPublisher;
    @Autowired TransactionTemplate txTemplate;

    KafkaConsumer<String, String> consumer;

    @BeforeEach
    void setUp() {
        consumer = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "it-prices-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class));
        consumer.subscribe(List.of(Topics.PRICES_INGESTED));
    }

    @AfterEach
    void tearDown() {
        consumer.close();
    }

    @Test
    void ingestaPublicaPriceIngested() {
        var day = LocalDate.of(2026, 1, 15);
        var prices = List.of(
                new HourlyPrice(OffsetDateTime.of(2026, 1, 15, 0, 0, 0, 0, ZoneOffset.ofHours(1)),
                        new BigDecimal("55.00")));

        commitStep.commit(day, prices);

        await().atMost(10, SECONDS).untilAsserted(() -> {
            var rec = pollByKey(consumer, day.toString());
            assertThat(rec).isNotNull();
            assertThat(rec).contains("\"eventType\":\"PriceIngested\"");
            assertThat(rec).contains("2026-01-15");
        });
    }

    @Test
    void rollbackNoPublicaNada() {
        var day = LocalDate.of(2026, 2, 1);
        var prices = List.of(
                new HourlyPrice(OffsetDateTime.of(2026, 2, 1, 0, 0, 0, 0, ZoneOffset.ofHours(1)),
                        new BigDecimal("50.00")));

        assertThatThrownBy(() -> txTemplate.executeWithoutResult(status -> {
            priceEventPublisher.publish(new PriceIngested(
                    UUID.randomUUID(), "PriceIngested", 1,
                    OffsetDateTime.now(), day,
                    List.of(new PriceIngested.HourPrice(prices.get(0).hour(), prices.get(0).priceEurMwh()))));
            throw new RuntimeException("boom intencional");
        })).hasMessage("boom intencional");

        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3))
                .untilAsserted(() ->
                        assertThat(pollByKey(consumer, day.toString())).isNull());
    }

    @Test
    void fallbackSinTransaccionPublicaIgual() {
        var day = LocalDate.of(2026, 3, 1);
        priceEventPublisher.publish(new PriceIngested(
                UUID.randomUUID(), "PriceIngested", 1,
                OffsetDateTime.now(), day,
                List.of(new PriceIngested.HourPrice(
                        OffsetDateTime.of(2026, 3, 1, 0, 0, 0, 0, ZoneOffset.ofHours(1)),
                        new BigDecimal("48.00")))));

        await().atMost(10, SECONDS).untilAsserted(() -> {
            var rec = pollByKey(consumer, day.toString());
            assertThat(rec).isNotNull();
            assertThat(rec).contains("\"eventType\":\"PriceIngested\"");
        });
    }

}
