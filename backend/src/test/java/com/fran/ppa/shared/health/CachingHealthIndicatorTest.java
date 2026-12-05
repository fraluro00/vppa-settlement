package com.fran.ppa.shared.health;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.health.contributor.Status;

class CachingHealthIndicatorTest {

    /** Reloj manual: el test avanza el tiempo sin esperar. */
    static class ManualClock extends Clock {
        private Instant now = Instant.parse("2026-12-05T10:00:00Z");

        void advance(Duration d) { now = now.plus(d); }

        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    private final ManualClock clock = new ManualClock();
    private final AtomicInteger comprobaciones = new AtomicInteger();

    private CachingHealthIndicator conCache(HealthIndicator delegado) {
        return new CachingHealthIndicator(delegado, clock, Duration.ofSeconds(30));
    }

    @Test
    void duranteElTiempoDeCacheNoSeVuelveAComprobar() {
        var sonda = conCache(() -> {
            comprobaciones.incrementAndGet();
            return Health.up().withDetail("database", "PostgreSQL").build();
        });

        for (int i = 0; i < 50; i++) assertThat(sonda.health().getStatus()).isEqualTo(Status.UP);
        clock.advance(Duration.ofSeconds(29));
        sonda.health();

        assertThat(comprobaciones.get()).isEqualTo(1);
    }

    @Test
    void alCaducarLaCacheSeVuelveAComprobar() {
        var sonda = conCache(() -> {
            comprobaciones.incrementAndGet();
            return Health.up().build();
        });

        sonda.health();
        clock.advance(Duration.ofSeconds(31));
        sonda.health();

        assertThat(comprobaciones.get()).isEqualTo(2);
    }

    @Test
    void conservaLosDetallesDeLaSondaOriginal() {
        var sonda = conCache(() -> Health.up().withDetail("database", "PostgreSQL").withDetail("validationQuery", "isValid()").build());

        assertThat(sonda.health().getDetails()).containsEntry("database", "PostgreSQL").containsEntry("validationQuery", "isValid()");
    }

    @Test
    void unaCaidaTambienSeGuardaYUnaRecuperacionSeDetectaAlCaducar() {
        var arriba = new java.util.concurrent.atomic.AtomicBoolean(false);
        var sonda = conCache(() -> {
            comprobaciones.incrementAndGet();
            return arriba.get() ? Health.up().build() : Health.down().build();
        });

        assertThat(sonda.health().getStatus()).isEqualTo(Status.DOWN);
        arriba.set(true);
        assertThat(sonda.health().getStatus()).as("aún cacheado").isEqualTo(Status.DOWN);
        clock.advance(Duration.ofSeconds(31));
        assertThat(sonda.health().getStatus()).isEqualTo(Status.UP);
        assertThat(comprobaciones.get()).isEqualTo(2);
    }

    @Test
    void siLaSondaLanzaUnaExcepcionEsDownConSoloElTipoYSeGuarda() {
        var sonda = conCache(() -> {
            comprobaciones.incrementAndGet();
            throw new IllegalStateException("jdbc:postgresql://host-secreto.aivencloud.com:1234/defaultdb");
        });

        var salud = sonda.health();
        sonda.health();

        assertThat(salud.getStatus()).isEqualTo(Status.DOWN);
        assertThat(salud.getDetails()).containsEntry("error", "IllegalStateException");
        assertThat(salud.getDetails().toString()).doesNotContain("aivencloud");
        assertThat(comprobaciones.get()).isEqualTo(1);
    }

    // ── La sonda real de la base de datos ────────────────────────────────────────────────────────

    @Test
    void laSondaDeLaBaseDeDatosTomaUnaConexionPorVentanaAunqueLleguenMuchasPeticiones() throws SQLException {
        var conexion = mock(Connection.class);
        var metadatos = mock(java.sql.DatabaseMetaData.class);
        when(metadatos.getDatabaseProductName()).thenReturn("PostgreSQL");
        when(conexion.getMetaData()).thenReturn(metadatos);
        when(conexion.isValid(org.mockito.ArgumentMatchers.anyInt())).thenReturn(true);
        var dataSource = mock(DataSource.class);
        when(dataSource.getConnection()).thenReturn(conexion);
        var sonda = new HealthConfig().dbHealthIndicator(dataSource, clock, Duration.ofSeconds(30));

        assertThat(sonda.health().getStatus()).isEqualTo(Status.UP);
        var conexionesPorComprobacion = org.mockito.Mockito.mockingDetails(dataSource).getInvocations().size();
        assertThat(conexionesPorComprobacion).isPositive(); // la sonda de Boot toma alguna conexión por comprobación

        for (int i = 0; i < 100; i++) assertThat(sonda.health().getStatus()).isEqualTo(Status.UP);
        assertThat(org.mockito.Mockito.mockingDetails(dataSource).getInvocations()).hasSize(conexionesPorComprobacion);

        clock.advance(Duration.ofSeconds(31));
        sonda.health();
        assertThat(org.mockito.Mockito.mockingDetails(dataSource).getInvocations()).hasSize(2 * conexionesPorComprobacion);
    }

    @Test
    void conLaBaseDeDatosCaidaLaPrimeraSondaEsperaYLasDemasReutilizanSuResultado() throws SQLException {
        var dataSource = mock(DataSource.class);
        when(dataSource.getConnection()).thenThrow(new SQLException("Connection to aiven refused"));
        var sonda = new HealthConfig().dbHealthIndicator(dataSource, clock, Duration.ofSeconds(30));

        for (int i = 0; i < 100; i++) assertThat(sonda.health().getStatus()).isEqualTo(Status.DOWN);

        verify(dataSource, times(1)).getConnection();
    }
}
