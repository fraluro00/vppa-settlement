package com.fran.ppa.shared.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.kafka.clients.CommonClientConfigs;
import org.apache.kafka.common.config.SslConfigs;
import org.junit.jupiter.api.Test;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.kafka.autoconfigure.SslBundleSslEngineFactory;
import org.springframework.boot.ssl.SslBundle;

class KafkaClientSettingsTest {

    private static final List<String> SERVIDORES = List.of("a:9093", "b:9093");

    @Test
    void aplicaLosServidoresYConservaLoDemas() {
        var base = Map.<String, Object>of("acks", "all");

        var resultado = KafkaClientSettings.withConnection(base, KafkaConnectionDetails.Configuration.of(SERVIDORES));

        assertThat(resultado).containsEntry(CommonClientConfigs.BOOTSTRAP_SERVERS_CONFIG, SERVIDORES)
                .containsEntry("acks", "all");
    }

    @Test
    void noModificaElMapaDeEntrada() {
        var base = new HashMap<String, Object>(Map.of("acks", "all"));

        KafkaClientSettings.withConnection(base, KafkaConnectionDetails.Configuration.of(SERVIDORES, mock(SslBundle.class), "SSL"));

        assertThat(base).containsOnlyKeys("acks");
    }

    @Test
    void conUnBundleSslUsaLaFactoriaDeSslDeBootYGuardaElBundle() {
        var bundle = mock(SslBundle.class);

        var resultado = KafkaClientSettings.withConnection(
                Map.of(), KafkaConnectionDetails.Configuration.of(SERVIDORES, bundle, "SSL"));

        assertThat(resultado).containsEntry(SslConfigs.SSL_ENGINE_FACTORY_CLASS_CONFIG, SslBundleSslEngineFactory.class)
                .containsEntry(SslBundle.class.getName(), bundle)
                .containsEntry(CommonClientConfigs.SECURITY_PROTOCOL_CONFIG, "SSL");
    }

    @Test
    void sinBundleNiProtocoloNoSeAnadeNadaDeSeguridad() {
        var resultado = KafkaClientSettings.withConnection(Map.of(), KafkaConnectionDetails.Configuration.of(SERVIDORES));

        assertThat(resultado).doesNotContainKeys(SslConfigs.SSL_ENGINE_FACTORY_CLASS_CONFIG,
                SslBundle.class.getName(), CommonClientConfigs.SECURITY_PROTOCOL_CONFIG);
    }

    @Test
    void unProtocoloVacioNoSePropaga() {
        var resultado = KafkaClientSettings.withConnection(
                Map.of(), KafkaConnectionDetails.Configuration.of(SERVIDORES, null, ""));

        assertThat(resultado).doesNotContainKey(CommonClientConfigs.SECURITY_PROTOCOL_CONFIG);
    }

    @Test
    void elProtocoloSeAplicaAunqueNoHayaBundle() {
        var resultado = KafkaClientSettings.withConnection(
                Map.of(), KafkaConnectionDetails.Configuration.of(SERVIDORES, null, "SASL_SSL"));

        assertThat(resultado).containsEntry(CommonClientConfigs.SECURITY_PROTOCOL_CONFIG, "SASL_SSL");
    }
}
