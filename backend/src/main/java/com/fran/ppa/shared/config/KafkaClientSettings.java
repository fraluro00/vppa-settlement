package com.fran.ppa.shared.config;

import java.util.HashMap;
import java.util.Map;
import org.apache.kafka.clients.CommonClientConfigs;
import org.apache.kafka.common.config.SslConfigs;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.kafka.autoconfigure.SslBundleSslEngineFactory;
import org.springframework.boot.ssl.SslBundle;
import org.springframework.util.StringUtils;

/**
 * Lo que Spring Boot aplica a cada cliente Kafka a partir de {@link KafkaConnectionDetails}: los servidores, el
 * protocolo de seguridad y el bundle SSL ({@code spring.kafka.ssl.bundle}). Los productores y consumidores de la
 * aplicación se construyen a mano (serializadores y deserializadores propios), así que lo repiten aquí; si solo se
 * copiaran los servidores, el cliente se conectaría sin TLS y el handshake con Aiven fallaría.
 */
final class KafkaClientSettings {

    private KafkaClientSettings() {}

    /** Devuelve una copia de {@code base} con la conexión indicada aplicada. */
    static Map<String, Object> withConnection(Map<String, Object> base, KafkaConnectionDetails.Configuration connection) {
        var settings = new HashMap<>(base);
        settings.put(CommonClientConfigs.BOOTSTRAP_SERVERS_CONFIG, connection.getBootstrapServers());
        if (StringUtils.hasLength(connection.getSecurityProtocol())) {
            settings.put(CommonClientConfigs.SECURITY_PROTOCOL_CONFIG, connection.getSecurityProtocol());
        }
        var bundle = connection.getSslBundle();
        if (bundle != null) {
            settings.put(SslConfigs.SSL_ENGINE_FACTORY_CLASS_CONFIG, SslBundleSslEngineFactory.class);
            settings.put(SslBundle.class.getName(), bundle);
        }
        return settings;
    }
}
