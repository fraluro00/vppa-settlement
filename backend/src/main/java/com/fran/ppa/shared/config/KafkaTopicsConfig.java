package com.fran.ppa.shared.config;

import com.fran.ppa.shared.events.Topics;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Crea los topics al arrancar. El plan gratuito de Aiven admite 5 topics de 2 particiones:
 * usamos 4 y nunca más de 2 particiones.
 * <p>
 * El {@code KafkaAdmin} es el de Spring Boot, no uno propio: en Boot 4 el SSL de {@code spring.kafka.ssl.bundle}
 * le llega a través de {@code KafkaConnectionDetails}, y uno construido a mano solo copiaba los servidores y se
 * conectaba sin TLS. {@code spring.kafka.admin.fail-fast} es {@code false} por defecto: si el broker no responde
 * al arrancar, la aplicación sigue (con las comprobaciones de readiness para saberlo).
 */
@Configuration
public class KafkaTopicsConfig {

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
