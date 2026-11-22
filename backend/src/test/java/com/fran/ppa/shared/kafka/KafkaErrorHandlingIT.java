package com.fran.ppa.shared.kafka;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.fran.ppa.shared.events.PriceIngested;
import com.fran.ppa.shared.events.Topics;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;

class KafkaErrorHandlingIT extends AbstractKafkaIT {

    @TestConfiguration
    static class DltProbeConfig {

        static final String PROBE_TOPIC = "test.dlt-probe";
        static final AtomicInteger callCount = new AtomicInteger(0);

        @Bean
        NewTopic dltProbeTopic() {
            return TopicBuilder.name(PROBE_TOPIC).partitions(1).replicas(1).build();
        }

        @KafkaListener(topics = PROBE_TOPIC,
                       groupId = "test-dlt-probe",
                       containerFactory = "priceIngestedListenerContainerFactory")
        public void onMessage(PriceIngested event) {
            callCount.incrementAndGet();
            throw new RuntimeException("fallo de prueba DLT");
        }
    }

    @Autowired KafkaTemplate<String, Object> kafkaTemplate;
    KafkaConsumer<String, String> dltConsumer;
    final List<ConsumerRecord<String, String>> dltRecords = new ArrayList<>();

    @BeforeEach
    void setUp() {
        DltProbeConfig.callCount.set(0);
        dltRecords.clear();
        dltConsumer = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "it-dlt-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class));
        dltConsumer.subscribe(List.of(Topics.DEAD_LETTER));
    }

    @AfterEach
    void tearDown() {
        dltConsumer.close();
    }

    @Test
    void consumidorFallaAlmacenaEnDlt() {
        var key = UUID.randomUUID().toString();
        kafkaTemplate.send(DltProbeConfig.PROBE_TOPIC, key,
                new PriceIngested(UUID.randomUUID(), "PriceIngested", 1,
                        OffsetDateTime.now(), LocalDate.of(2026, 5, 1), List.of()));

        // 1 intento original + 3 reintentos = 4 invocaciones
        await().atMost(30, SECONDS).untilAsserted(() ->
                assertThat(DltProbeConfig.callCount.get()).isEqualTo(4));

        // El mensaje llega a DLT con cabeceras de origen
        await().atMost(10, SECONDS).untilAsserted(() -> {
            drainDlt();
            var rec = findByKey(key);
            assertThat(rec).isNotNull();
            assertThat(headerValue(rec, "kafka_dlt-original-topic")).isEqualTo(DltProbeConfig.PROBE_TOPIC);
            assertThat(headerValue(rec, "kafka_dlt-exception-fqcn")).contains("ListenerExecutionFailedException");
        });
    }

    @Test
    void jsonInvalidoVaDirectoADltYNoBloqueaParticion() throws Exception {
        var poisonKey = UUID.randomUUID().toString();
        try (var rawProducer = new KafkaProducer<String, String>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName(),
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName()))) {
            rawProducer.send(new ProducerRecord<>(DltProbeConfig.PROBE_TOPIC, poisonKey, "not-valid-json")).get();
        }

        // DeserializationException no reintentable: va directo a DLT sin invocar al listener
        await().atMost(10, SECONDS).untilAsserted(() -> {
            drainDlt();
            assertThat(findByKey(poisonKey)).isNotNull();
            assertThat(headerValue(findByKey(poisonKey), "kafka_dlt-original-topic"))
                    .isEqualTo(DltProbeConfig.PROBE_TOPIC);
        });
        assertThat(DltProbeConfig.callCount.get()).isEqualTo(0);

        // La partición no queda bloqueada: el siguiente mensaje se procesa
        var validKey = UUID.randomUUID().toString();
        kafkaTemplate.send(DltProbeConfig.PROBE_TOPIC, validKey,
                new PriceIngested(UUID.randomUUID(), "PriceIngested", 1,
                        OffsetDateTime.now(), LocalDate.of(2026, 6, 1), List.of()));
        await().atMost(30, SECONDS).untilAsserted(() ->
                assertThat(DltProbeConfig.callCount.get()).isGreaterThan(0));
    }

    private void drainDlt() {
        dltConsumer.poll(Duration.ofMillis(500)).forEach(dltRecords::add);
    }

    private ConsumerRecord<String, String> findByKey(String key) {
        return dltRecords.stream().filter(r -> key.equals(r.key())).findFirst().orElse(null);
    }

    private String headerValue(ConsumerRecord<String, String> rec, String headerName) {
        var header = rec.headers().lastHeader(headerName);
        return header != null ? new String(header.value()) : null;
    }
}
