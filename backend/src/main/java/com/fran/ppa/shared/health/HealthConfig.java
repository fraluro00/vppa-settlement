package com.fran.ppa.shared.health;

import java.time.Clock;
import java.time.Duration;
import javax.sql.DataSource;
import org.apache.kafka.clients.admin.Admin;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.jdbc.health.DataSourceHealthIndicator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaAdmin;

@Configuration
class HealthConfig {

    /**
     * La sonda de la base de datos, con caché. Sustituye a la de Boot (management.health.db.enabled=false): mismo
     * componente «db» y mismos detalles, pero una ráfaga de peticiones anónimas a readiness no agota el pool.
     */
    @Bean
    CachingHealthIndicator dbHealthIndicator(
            DataSource dataSource,
            Clock clock,
            @Value("${app.health.db.cache-ttl:PT30S}") Duration cacheTtl) {
        return new CachingHealthIndicator(new DataSourceHealthIndicator(dataSource), clock, cacheTtl);
    }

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
