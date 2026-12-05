package com.fran.ppa.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.apache.kafka.common.config.SslConfigs;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.ssl.SslAutoConfiguration;
import org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration;
import org.springframework.boot.kafka.autoconfigure.SslBundleSslEngineFactory;
import org.springframework.boot.ssl.SslBundle;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import tools.jackson.databind.json.JsonMapper;

/**
 * El bundle SSL de {@code spring.kafka.ssl.bundle} (el que usa el perfil demo contra Aiven) debe llegar a TODOS los
 * clientes Kafka de la aplicación: administrador, productor, plantilla del DLT y los dos consumidores. Con una
 * conexión TLS sin él, el handshake falla. Se comprueba sin broker, con la configuración real de los beans.
 */
class KafkaSslBundleConfigTest {

    @Configuration
    static class Apoyo {
        @Bean
        JsonMapper jsonMapper() {
            return JsonMapper.builder().build();
        }
    }

    private ApplicationContextRunner runner(String... propiedades) {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(SslAutoConfiguration.class, KafkaAutoConfiguration.class))
                .withUserConfiguration(Apoyo.class, KafkaProducerConfig.class, KafkaConsumerConfig.class,
                        KafkaTopicsConfig.class)
                .withPropertyValues("spring.kafka.bootstrap-servers=broker.example:9093")
                .withPropertyValues(propiedades);
    }

    private ApplicationContextRunner conSsl() {
        return runner(
                "spring.kafka.security.protocol=SSL",
                "spring.kafka.ssl.bundle=kafka",
                "spring.ssl.bundle.pem.kafka.truststore.certificate=classpath:kafka-ssl/ca.pem");
    }

    @Test
    void elAdministradorDeKafkaRecibeElBundle() {
        conSsl().run(ctx -> {
            var config = ctx.getBean(KafkaAdmin.class).getConfigurationProperties();

            assertThat(config).containsEntry(SslConfigs.SSL_ENGINE_FACTORY_CLASS_CONFIG, SslBundleSslEngineFactory.class)
                    .containsKey(SslBundle.class.getName())
                    .containsEntry("security.protocol", "SSL");
        });
    }

    @Test
    void elProductorRecibeElBundleYConservaSuConfiguracion() {
        conSsl().run(ctx -> {
            var config = ctx.getBean("producerFactory", ProducerFactory.class).getConfigurationProperties();

            assertThat(config).containsEntry(SslConfigs.SSL_ENGINE_FACTORY_CLASS_CONFIG, SslBundleSslEngineFactory.class)
                    .containsKey(SslBundle.class.getName())
                    .containsEntry("security.protocol", "SSL")
                    .containsEntry("enable.idempotence", true)
                    .containsEntry("acks", "all");
        });
    }

    @Test
    void laPlantillaDelDeadLetterRecibeElBundle() {
        conSsl().run(ctx -> {
            var plantilla = ctx.getBean("dltKafkaTemplate", KafkaTemplate.class);

            assertThat(plantilla.getProducerFactory().getConfigurationProperties())
                    .containsEntry(SslConfigs.SSL_ENGINE_FACTORY_CLASS_CONFIG, SslBundleSslEngineFactory.class)
                    .containsKey(SslBundle.class.getName());
        });
    }

    @Test
    void losDosConsumidoresRecibenElBundle() {
        conSsl().run(ctx -> {
            for (var nombre : new String[] {"priceIngestedConsumerFactory", "settlementCalculatedConsumerFactory"}) {
                var config = ctx.getBean(nombre, ConsumerFactory.class).getConfigurationProperties();

                assertThat(config).as(nombre)
                        .containsEntry(SslConfigs.SSL_ENGINE_FACTORY_CLASS_CONFIG, SslBundleSslEngineFactory.class)
                        .containsKey(SslBundle.class.getName())
                        .containsEntry("security.protocol", "SSL");
            }
        });
    }

    @Test
    void todosLosClientesUsanLosServidoresConfigurados() {
        conSsl().run(ctx -> {
            assertThat(ctx.getBean("producerFactory", ProducerFactory.class).getConfigurationProperties())
                    .extractingByKey("bootstrap.servers").asList().containsExactly("broker.example:9093");
            assertThat(ctx.getBean("priceIngestedConsumerFactory", ConsumerFactory.class).getConfigurationProperties())
                    .extractingByKey("bootstrap.servers").asList().containsExactly("broker.example:9093");
        });
    }

    @Test
    void sinBundleNingunClienteLlevaConfiguracionSsl() {
        runner().run(ctx -> {
            assertThat(ctx.getBean(KafkaAdmin.class).getConfigurationProperties())
                    .doesNotContainKeys(SslConfigs.SSL_ENGINE_FACTORY_CLASS_CONFIG, SslBundle.class.getName());
            assertThat(ctx.getBean("producerFactory", ProducerFactory.class).getConfigurationProperties())
                    .doesNotContainKeys(SslConfigs.SSL_ENGINE_FACTORY_CLASS_CONFIG, SslBundle.class.getName());
            assertThat(ctx.getBean("priceIngestedConsumerFactory", ConsumerFactory.class).getConfigurationProperties())
                    .doesNotContainKeys(SslConfigs.SSL_ENGINE_FACTORY_CLASS_CONFIG, SslBundle.class.getName());
        });
    }

    // ── Verificación del nombre del host del broker (I-8) ────────────────────────────────────────

    /** Nadie debe poner ssl.endpoint.identification.algorithm vacío: el cliente dejaría de comprobar el nombre del host. */
    private static final String ALGORITMO = "ssl.endpoint.identification.algorithm";

    private static void sinDesactivarLaVerificacionDeHost(java.util.Map<String, Object> config, String cliente) {
        assertThat(config.get(ALGORITMO)).as(cliente + ": " + ALGORITMO)
                .satisfiesAnyOf(valor -> assertThat(valor).isNull(),
                        valor -> assertThat(valor.toString()).isNotBlank());
    }

    @Test
    void ningunClienteKafkaDesactivaLaVerificacionDelNombreDelHost() {
        conSsl().run(ctx -> {
            sinDesactivarLaVerificacionDeHost(ctx.getBean(KafkaAdmin.class).getConfigurationProperties(), "administrador");
            sinDesactivarLaVerificacionDeHost(
                    ctx.getBean("producerFactory", ProducerFactory.class).getConfigurationProperties(), "productor");
            sinDesactivarLaVerificacionDeHost(
                    ctx.getBean("dltKafkaTemplate", KafkaTemplate.class).getProducerFactory().getConfigurationProperties(), "DLT");
            for (var nombre : new String[] {"priceIngestedConsumerFactory", "settlementCalculatedConsumerFactory"}) {
                sinDesactivarLaVerificacionDeHost(ctx.getBean(nombre, ConsumerFactory.class).getConfigurationProperties(), nombre);
            }
        });
    }

    @Test
    void elComprobadorSenalaUnValorVacioOEnBlanco() {
        for (var vacio : new String[] {"", "  "}) {
            org.assertj.core.api.Assertions.assertThatThrownBy(
                            () -> sinDesactivarLaVerificacionDeHost(java.util.Map.of(ALGORITMO, vacio), "cliente"))
                    .isInstanceOf(AssertionError.class);
        }
        sinDesactivarLaVerificacionDeHost(java.util.Map.of(ALGORITMO, "https"), "cliente");
        sinDesactivarLaVerificacionDeHost(java.util.Map.of(), "cliente");
    }

    @Test
    void unValorVacioConfiguradoPorPropiedadesLlegaAlClienteYElComprobadorLoSenala() {
        runner("spring.kafka.properties.ssl.endpoint.identification.algorithm=").run(ctx -> {
            var config = ctx.getBean("producerFactory", ProducerFactory.class).getConfigurationProperties();

            org.assertj.core.api.Assertions.assertThatThrownBy(() -> sinDesactivarLaVerificacionDeHost(config, "productor"))
                    .isInstanceOf(AssertionError.class);
        });
    }

    @Test
    void sinConfigurarNadaElClienteUsaElValorPorDefectoDeKafkaQueVerificaElHost() {
        var porDefecto = org.apache.kafka.clients.admin.AdminClientConfig.configDef().defaultValues()
                .get(ALGORITMO);

        assertThat(porDefecto).isEqualTo("https");
    }
}

