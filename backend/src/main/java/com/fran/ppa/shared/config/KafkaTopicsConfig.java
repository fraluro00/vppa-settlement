package com.fran.ppa.shared.config;

import com.fran.ppa.shared.events.Topics;
import java.util.HashMap;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;

/**
 * Crea los topics al arrancar. El plan gratuito de Aiven admite 5 topics de 2 particiones:
 * usamos 4 y nunca más de 2 particiones.
 */
@Configuration
public class KafkaTopicsConfig {

    @Bean
    KafkaAdmin kafkaAdmin(KafkaProperties props, KafkaConnectionDetails connectionDetails) {
        var cfg = new HashMap<>(props.buildAdminProperties());
        cfg.put(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG,
                String.join(",", connectionDetails.getBootstrapServers()));
        var admin = new KafkaAdmin(cfg);
        admin.setFatalIfBrokerNotAvailable(false);
        return admin;
    }

    @Bean
    NewTopic pricesIngested() {
        return TopicBuilder.name(Topics.PRICES_INGESTED).partitions(2).replicas(1).build();
    }

    @Bean
    NewTopic contractsEvents() {
        return TopicBuilder.name(Topics.CONTRACTS_EVENTS).partitions(2).replicas(1).build();
    }

    @Bean
    NewTopic settlementCalculated() {
        return TopicBuilder.name(Topics.SETTLEMENT_CALCULATED).partitions(2).replicas(1).build();
    }

    @Bean
    NewTopic deadLetter() {
        return TopicBuilder.name(Topics.DEAD_LETTER).partitions(1).replicas(1).build();
    }
}
