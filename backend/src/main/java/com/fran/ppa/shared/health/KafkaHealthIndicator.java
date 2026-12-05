package com.fran.ppa.shared.health;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.DescribeClusterOptions;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;

/**
 * Comprueba que se llega al clúster de Kafka (describeCluster). Forma parte de {@code readiness}, nunca de
 * {@code liveness}: que Kafka no responda no es motivo para reiniciar la aplicación.
 * <p>
 * Reutiliza un único cliente (se reconecta solo) y guarda el resultado unos segundos, para que las sondas
 * frecuentes no abran una conexión cada vez ni encadenen esperas de varios segundos.
 */
public class KafkaHealthIndicator implements HealthIndicator, AutoCloseable {

    private final Map<String, Object> adminConfig;
    private final Function<Map<String, Object>, Admin> adminFactory;
    private final Clock clock;
    private final Duration timeout;
    private final Duration cacheTtl;

    private Admin admin;
    private Health cached;
    private Instant cachedAt;

    public KafkaHealthIndicator(Map<String, Object> adminConfig, Function<Map<String, Object>, Admin> adminFactory,
            Clock clock, Duration timeout, Duration cacheTtl) {
        this.adminConfig = adminConfig;
        this.adminFactory = adminFactory;
        this.clock = clock;
        this.timeout = timeout;
        this.cacheTtl = cacheTtl;
    }

    @Override
    public synchronized Health health() {
        var now = clock.instant();
        if (cached != null && now.isBefore(cachedAt.plus(cacheTtl))) return cached;
        cached = check();
        cachedAt = now;
        return cached;
    }

    private Health check() {
        try {
            var result = client().describeCluster(new DescribeClusterOptions().timeoutMs((int) timeout.toMillis()));
            var nodes = result.nodes().get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            if (nodes.isEmpty()) return Health.down().withDetail("error", "el clúster no devuelve brokers").build();
            var clusterId = result.clusterId().get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            return Health.up().withDetail("clusterId", clusterId).withDetail("nodes", nodes.size()).build();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Health.down().withDetail("error", "interrumpido").build();
        } catch (ExecutionException | TimeoutException | RuntimeException e) {
            // Solo el tipo: el mensaje puede llevar hosts o rutas, y estos detalles los ve un ADMIN pero no se registran.
            var cause = e instanceof ExecutionException && e.getCause() != null ? e.getCause() : e;
            return Health.down().withDetail("error", cause.getClass().getSimpleName()).build();
        }
    }

    private Admin client() {
        if (admin == null) admin = adminFactory.apply(adminConfig);
        return admin;
    }

    @Override
    public synchronized void close() {
        if (admin != null) {
            admin.close(Duration.ofSeconds(2));
            admin = null;
        }
    }
}
