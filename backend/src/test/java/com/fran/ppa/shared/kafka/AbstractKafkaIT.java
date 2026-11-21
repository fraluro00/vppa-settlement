package com.fran.ppa.shared.kafka;

import java.time.Duration;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
public abstract class AbstractKafkaIT {

    @ServiceConnection
    protected static KafkaContainer kafka = new KafkaContainer("apache/kafka:4.1.0");

    @ServiceConnection
    protected static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    static {
        kafka.start();
        postgres.start();
    }

    protected static String pollByKey(KafkaConsumer<String, String> consumer, String key) {
        ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(500));
        for (var rec : records) {
            if (key.equals(rec.key())) {
                return rec.value();
            }
        }
        return null;
    }
}
