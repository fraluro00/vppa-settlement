package com.fran.ppa.shared.health;

import java.time.Clock;
import java.time.Duration;
import org.apache.kafka.clients.admin.Admin;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaAdmin;

@Configuration
class HealthConfig {

    /** El bean se llama kafkaHealthIndicator: el componente se llama «kafka» en la respuesta de health. */
    @Bean
    KafkaHealthIndicator kafkaHealthIndicator(
            KafkaAdmin kafkaAdmin,
            Clock clock,
            @Value("${app.health.kafka.timeout:PT3S}") Duration timeout,
            @Value("${app.health.kafka.cache-ttl:PT30S}") Duration cacheTtl) {
        // Las propiedades del KafkaAdmin ya llevan el SSL y los servidores de Boot (también los del Testcontainer).
        return new KafkaHealthIndicator(kafkaAdmin.getConfigurationProperties(), Admin::create, clock, timeout, cacheTtl);
    }
}
