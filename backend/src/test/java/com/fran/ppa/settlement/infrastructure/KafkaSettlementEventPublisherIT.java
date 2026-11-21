package com.fran.ppa.settlement.infrastructure;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.fran.ppa.contracts.application.CreateContractCommand;
import com.fran.ppa.contracts.application.CreateContractUseCase;
import com.fran.ppa.contracts.domain.PpaType;
import com.fran.ppa.contracts.domain.Technology;
import com.fran.ppa.settlement.application.SettlementEventPublisher;
import com.fran.ppa.settlement.domain.ContractForSettlement;
import com.fran.ppa.settlement.domain.EnergySource;
import com.fran.ppa.settlement.domain.SettlementType;
import com.fran.ppa.settlement.domain.SpotHourlyPrice;
import com.fran.ppa.settlement.application.SettleContractUseCase;
import com.fran.ppa.shared.events.SettlementCalculated;
import com.fran.ppa.shared.events.Topics;
import com.fran.ppa.shared.kafka.AbstractKafkaIT;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.ArrayList;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

class KafkaSettlementEventPublisherIT extends AbstractKafkaIT {

    @Autowired SettleContractUseCase settleContractUseCase;
    @Autowired SettlementEventPublisher settlementEventPublisher;
    @Autowired CreateContractUseCase createContractUseCase;
    @Autowired TransactionTemplate txTemplate;

    KafkaConsumer<String, String> consumer;

    @BeforeEach
    void setUp() {
        consumer = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "it-settlement-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class));
        consumer.subscribe(List.of(Topics.SETTLEMENT_CALCULATED));
    }

    @AfterEach
    void tearDown() {
        consumer.close();
    }

    @Test
    void liquidacionPublicaSettlementCalculated() {
        var saved = createContractUseCase.create(new CreateContractCommand(
                "Acme Settlement IT", PpaType.VIRTUAL, Technology.SOLAR,
                new BigDecimal("50.00"), new BigDecimal("10.00"),
                LocalDate.of(2026, 1, 1), null));
        var contractId = saved.id();
        var contract = new ContractForSettlement(
                contractId, EnergySource.SOLAR, SettlementType.VIRTUAL,
                new BigDecimal("50.00"), new BigDecimal("10.00"),
                LocalDate.of(2026, 1, 1), null);
        var period = YearMonth.of(2026, 1);

        var prices = buildHourlyPrices(period);
        settleContractUseCase.settle(contract, period, prices);

        await().atMost(15, SECONDS).untilAsserted(() -> {
            var rec = pollByKey(consumer, contractId.toString());
            assertThat(rec).isNotNull();
            assertThat(rec).contains("\"eventType\":\"SettlementCalculated\"");
            assertThat(rec).contains(contractId.toString());
        });
    }

    @Test
    void rollbackNoPublicaNada() {
        var contractId = UUID.randomUUID();

        assertThatThrownBy(() -> txTemplate.executeWithoutResult(status -> {
            settlementEventPublisher.publish(new SettlementCalculated(
                    UUID.randomUUID(), "SettlementCalculated", 1,
                    OffsetDateTime.now(),
                    UUID.randomUUID(), contractId, "2026-01",
                    new BigDecimal("100.00"), new BigDecimal("2.00"), 744, 744));
            throw new RuntimeException("boom intencional");
        })).hasMessage("boom intencional");

        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3))
                .untilAsserted(() ->
                        assertThat(pollByKey(consumer, contractId.toString())).isNull());
    }

    @Test
    void fallbackSinTransaccionPublicaIgual() {
        var contractId = UUID.randomUUID();
        settlementEventPublisher.publish(new SettlementCalculated(
                UUID.randomUUID(), "SettlementCalculated", 1,
                OffsetDateTime.now(),
                UUID.randomUUID(), contractId, "2026-01",
                new BigDecimal("100.00"), new BigDecimal("2.00"), 744, 744));

        await().atMost(10, SECONDS).untilAsserted(() -> {
            var rec = pollByKey(consumer, contractId.toString());
            assertThat(rec).isNotNull();
            assertThat(rec).contains("\"eventType\":\"SettlementCalculated\"");
        });
    }

    private List<SpotHourlyPrice> buildHourlyPrices(YearMonth period) {
        var prices = new ArrayList<SpotHourlyPrice>();
        var base = period.atDay(1).atStartOfDay().atOffset(ZoneOffset.ofHours(1));
        for (int h = 0; h < period.lengthOfMonth() * 24; h++) {
            prices.add(new SpotHourlyPrice(base.plusHours(h), new BigDecimal("45.00")));
        }
        return prices;
    }

}
