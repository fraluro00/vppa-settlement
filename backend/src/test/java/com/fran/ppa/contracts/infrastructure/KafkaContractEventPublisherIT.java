package com.fran.ppa.contracts.infrastructure;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.fran.ppa.contracts.application.ContractEventPublisher;
import com.fran.ppa.contracts.application.CreateContractCommand;
import com.fran.ppa.contracts.application.CreateContractUseCase;
import com.fran.ppa.contracts.domain.PpaType;
import com.fran.ppa.contracts.domain.Technology;
import com.fran.ppa.shared.events.ContractCreated;
import com.fran.ppa.shared.events.Topics;
import com.fran.ppa.shared.kafka.AbstractKafkaIT;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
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

class KafkaContractEventPublisherIT extends AbstractKafkaIT {

    @Autowired CreateContractUseCase createContractUseCase;
    @Autowired ContractEventPublisher contractEventPublisher;
    @Autowired TransactionTemplate txTemplate;

    KafkaConsumer<String, String> consumer;

    @BeforeEach
    void setUp() {
        consumer = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "it-contracts-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class));
        consumer.subscribe(List.of(Topics.CONTRACTS_EVENTS));
    }

    @AfterEach
    void tearDown() {
        consumer.close();
    }

    @Test
    void creaContratoPublicaContractCreated() {
        var cmd = new CreateContractCommand("Acme IT", PpaType.VIRTUAL, Technology.SOLAR,
                new BigDecimal("50.00"), new BigDecimal("10.00"),
                LocalDate.of(2026, 1, 1), null);

        var saved = createContractUseCase.create(cmd);

        await().atMost(10, SECONDS).untilAsserted(() -> {
            var rec = pollByKey(consumer, saved.id().toString());
            assertThat(rec).isNotNull();
            assertThat(rec).contains("\"eventType\":\"ContractCreated\"");
            assertThat(rec).contains(saved.id().toString());
        });
    }

    @Test
    void rollbackNoPublicaNada() {
        var contractId = UUID.randomUUID();

        assertThatThrownBy(() -> txTemplate.executeWithoutResult(status -> {
            contractEventPublisher.publish(new ContractCreated(
                    UUID.randomUUID(), "ContractCreated", 1,
                    OffsetDateTime.now(),
                    contractId, "Rollback Corp", "VIRTUAL", "SOLAR",
                    new BigDecimal("50.00"), new BigDecimal("10.00"),
                    LocalDate.of(2026, 1, 1), null));
            throw new RuntimeException("boom intencional");
        })).hasMessage("boom intencional");

        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3))
                .untilAsserted(() ->
                        assertThat(pollByKey(consumer, contractId.toString())).isNull());
    }

    @Test
    void fallbackSinTransaccionPublicaIgual() {
        var contractId = UUID.randomUUID();
        contractEventPublisher.publish(new ContractCreated(
                UUID.randomUUID(), "ContractCreated", 1,
                OffsetDateTime.now(),
                contractId, "FallbackCo", "VIRTUAL", "WIND",
                new BigDecimal("45.00"), new BigDecimal("5.00"),
                LocalDate.of(2026, 1, 1), null));

        await().atMost(10, SECONDS).untilAsserted(() -> {
            var rec = pollByKey(consumer, contractId.toString());
            assertThat(rec).isNotNull();
            assertThat(rec).contains("\"eventType\":\"ContractCreated\"");
        });
    }

}
