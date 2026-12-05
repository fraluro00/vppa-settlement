package com.fran.ppa.shared.health;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;

/**
 * Guarda el resultado de otra sonda unos segundos. Las sondas de salud son públicas y la de la base de datos toma una
 * conexión de un pool pequeño y hace un viaje de ida y vuelta a Aiven: sin caché, una ráfaga de peticiones anónimas
 * agotaría el pool y los hilos de Tomcat (0,1 CPU, 25 hilos) y, con la base de datos caída, cada una esperaría el
 * tiempo de espera de la conexión. La comprobación es exclusiva ({@code synchronized}): las demás esperan a la
 * primera y reutilizan su resultado.
 */
public class CachingHealthIndicator implements HealthIndicator {

    private final HealthIndicator delegate;
    private final Clock clock;
    private final Duration ttl;

    private Health cached;
    private Instant cachedAt;

    public CachingHealthIndicator(HealthIndicator delegate, Clock clock, Duration ttl) {
        this.delegate = delegate;
        this.clock = clock;
        this.ttl = ttl;
    }

    @Override
    public synchronized Health health() {
        var now = clock.instant();
        if (cached != null && now.isBefore(cachedAt.plus(ttl))) return cached;
        try {
            cached = delegate.health();
        } catch (RuntimeException e) {
            // Solo el tipo: el mensaje puede llevar la URL de la base de datos o rutas.
            cached = Health.down().withDetail("error", e.getClass().getSimpleName()).build();
        }
        cachedAt = now;
        return cached;
    }
}
