package com.fran.ppa.shared.health;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.DescribeClusterOptions;
import org.apache.kafka.clients.admin.DescribeClusterResult;
import org.apache.kafka.common.Node;
import org.apache.kafka.common.errors.TimeoutException;
import org.apache.kafka.common.internals.KafkaFutureImpl;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Status;

class KafkaHealthIndicatorTest {

    /** Reloj manual: el test avanza el tiempo sin esperar. */
    static class ManualClock extends Clock {
        private Instant now = Instant.parse("2026-12-05T10:00:00Z");

        void advance(Duration d) { now = now.plus(d); }

        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    private final ManualClock clock = new ManualClock();
    private final Admin admin = mock(Admin.class);
    private final AtomicInteger clientesCreados = new AtomicInteger();

    private KafkaHealthIndicator indicador(Duration timeout) {
        return new KafkaHealthIndicator(Map.of("bootstrap.servers", "x:9092"), config -> {
            clientesCreados.incrementAndGet();
            return admin;
        }, clock, timeout, Duration.ofSeconds(30));
    }

    private void clusterCon(int brokers) {
        var resultado = mock(DescribeClusterResult.class);
        var nodos = new KafkaFutureImpl<java.util.Collection<Node>>();
        nodos.complete(java.util.stream.IntStream.range(0, brokers).mapToObj(i -> new Node(i, "h" + i, 9092)).toList());
        var id = new KafkaFutureImpl<String>();
        id.complete("cluster-abc");
        when(resultado.nodes()).thenReturn(nodos);
        when(resultado.clusterId()).thenReturn(id);
        when(admin.describeCluster(any(DescribeClusterOptions.class))).thenReturn(resultado);
    }

    private void clusterQueFalla(Throwable causa) {
        var resultado = mock(DescribeClusterResult.class);
        var nodos = new KafkaFutureImpl<java.util.Collection<Node>>();
        nodos.completeExceptionally(causa);
        when(resultado.nodes()).thenReturn(nodos);
        when(admin.describeCluster(any(DescribeClusterOptions.class))).thenReturn(resultado);
    }

    @Test
    void conUnClusterQueRespondeEstaUpYDaElIdYElNumeroDeBrokers() {
        clusterCon(2);

        var salud = indicador(Duration.ofSeconds(3)).health();

        assertThat(salud.getStatus()).isEqualTo(Status.UP);
        assertThat(salud.getDetails()).containsEntry("clusterId", "cluster-abc").containsEntry("nodes", 2);
    }

    @Test
    void siElClusterFallaEstaDownConElTipoDelErrorYSinElMensaje() {
        clusterQueFalla(new TimeoutException("Timed out waiting for host-secreto.aivencloud.com:1234"));

        var salud = indicador(Duration.ofSeconds(3)).health();

        assertThat(salud.getStatus()).isEqualTo(Status.DOWN);
        assertThat(salud.getDetails()).containsEntry("error", "TimeoutException");
        assertThat(salud.getDetails().toString()).doesNotContain("aivencloud");
    }

    @Test
    void siElClusterNoRespondeAntesDelPlazoEstaDown() {
        var resultado = mock(DescribeClusterResult.class);
        when(resultado.nodes()).thenReturn(new KafkaFutureImpl<>()); // nunca se completa
        when(admin.describeCluster(any(DescribeClusterOptions.class))).thenReturn(resultado);

        var salud = indicador(Duration.ofMillis(50)).health();

        assertThat(salud.getStatus()).isEqualTo(Status.DOWN);
        assertThat(salud.getDetails()).containsEntry("error", "TimeoutException");
    }

    @Test
    void sinBrokersEstaDown() {
        clusterCon(0);

        assertThat(indicador(Duration.ofSeconds(3)).health().getStatus()).isEqualTo(Status.DOWN);
    }

    @Test
    void siNoSePuedeCrearElClienteEstaDownYSeReintentaLaVezSiguiente() {
        var intentos = new AtomicInteger();
        var indicador = new KafkaHealthIndicator(Map.of(), config -> {
            if (intentos.incrementAndGet() == 1) throw new org.apache.kafka.common.KafkaException("config inválida");
            return admin;
        }, clock, Duration.ofSeconds(3), Duration.ofSeconds(30));
        clusterCon(1);

        assertThat(indicador.health().getStatus()).isEqualTo(Status.DOWN);
        clock.advance(Duration.ofSeconds(31));
        assertThat(indicador.health().getStatus()).isEqualTo(Status.UP);
    }

    @Test
    void elResultadoSeGuardaDuranteElTiempoDeCacheYDespuesSeVuelveAComprobar() {
        clusterCon(1);
        var indicador = indicador(Duration.ofSeconds(3));

        indicador.health();
        indicador.health();
        clock.advance(Duration.ofSeconds(29));
        indicador.health();
        verify(admin, times(1)).describeCluster(any(DescribeClusterOptions.class));

        clock.advance(Duration.ofSeconds(2)); // 31 s desde la primera
        indicador.health();
        verify(admin, times(2)).describeCluster(any(DescribeClusterOptions.class));
    }

    @Test
    void unaCaidaSeDetectaAlCaducarLaCacheYUnaRecuperacionTambien() {
        clusterCon(1);
        var indicador = indicador(Duration.ofSeconds(3));
        assertThat(indicador.health().getStatus()).isEqualTo(Status.UP);

        clusterQueFalla(new TimeoutException("caído"));
        assertThat(indicador.health().getStatus()).as("aún cacheado").isEqualTo(Status.UP);
        clock.advance(Duration.ofSeconds(31));
        assertThat(indicador.health().getStatus()).isEqualTo(Status.DOWN);

        clusterCon(1);
        clock.advance(Duration.ofSeconds(31));
        assertThat(indicador.health().getStatus()).isEqualTo(Status.UP);
    }

    @Test
    void elClienteSeCreaUnaSolaVezYSeCierraAlCerrar() {
        clusterCon(1);
        var indicador = indicador(Duration.ofSeconds(3));

        indicador.health();
        clock.advance(Duration.ofSeconds(31));
        indicador.health();
        assertThat(clientesCreados.get()).isEqualTo(1);
        verify(admin, never()).close(any(Duration.class));

        indicador.close();

        verify(admin).close(any(Duration.class));
    }

    @Test
    void cerrarSinHaberComprobadoNadaNoFalla() {
        indicador(Duration.ofSeconds(3)).close();

        verify(admin, never()).close(any(Duration.class));
        assertThat(List.of(clientesCreados.get())).containsExactly(0);
    }
}
