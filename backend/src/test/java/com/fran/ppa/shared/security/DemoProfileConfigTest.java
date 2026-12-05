package com.fran.ppa.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.apache.catalina.valves.RemoteIpValve;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * El perfil demo (Render + Aiven): sin valores por defecto para secretos ni credenciales, así que la aplicación no
 * arranca si falta alguno, y con la configuración de Kafka, la base de datos y el proxy que espera el despliegue.
 */
class DemoProfileConfigTest {

    /** Variable de entorno obligatoria → propiedad que la usa. */
    private static final Map<String, String> OBLIGATORIAS = new LinkedHashMap<>();

    static {
        OBLIGATORIAS.put("DB_URL", "spring.datasource.url");
        OBLIGATORIAS.put("DB_USER", "spring.datasource.username");
        OBLIGATORIAS.put("DB_PASSWORD", "spring.datasource.password");
        OBLIGATORIAS.put("KAFKA_BOOTSTRAP", "spring.kafka.bootstrap-servers");
        OBLIGATORIAS.put("JWT_SECRET", "app.security.jwt-secret");
        OBLIGATORIAS.put("ADMIN_PASSWORD_HASH", "app.security.admin-password-hash");
        OBLIGATORIAS.put("VIEWER_PASSWORD_HASH", "app.security.viewer-password-hash");
        OBLIGATORIAS.put("CORS_ORIGINS", "app.cors.allowed-origins");
    }

    /** Los únicos placeholders del perfil que pueden llevar valor por defecto: no son secretos. */
    private static final List<String> CON_DEFAULT_PERMITIDO =
            List.of("KAFKA_CA", "KAFKA_CERT", "KAFKA_KEY", "PORT", "REMOTE_IP_INTERNAL_PROXIES");

    private static String yml(String nombre) throws Exception {
        try (var is = DemoProfileConfigTest.class.getClassLoader().getResourceAsStream(nombre)) {
            assertThat(is).as(nombre + " debe existir en el classpath").isNotNull();
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** El entorno del perfil indicado, sin las variables de entorno ni las propiedades del sistema de quien ejecuta el test. */
    private static ConfigurableEnvironment entorno(String perfil, Map<String, String> variables) {
        var entorno = new java.util.concurrent.atomic.AtomicReference<ConfigurableEnvironment>();
        var runner = new ApplicationContextRunner()
                .withInitializer(ctx -> {
                    ctx.getEnvironment().getPropertySources().remove("systemEnvironment");
                    ctx.getEnvironment().getPropertySources().remove("systemProperties");
                })
                .withInitializer(new ConfigDataApplicationContextInitializer());
        if (perfil != null) runner = runner.withPropertyValues("spring.profiles.active=" + perfil);
        runner = runner.withPropertyValues(variables.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).toArray(String[]::new));
        runner.run(ctx -> entorno.set(ctx.getEnvironment()));
        return entorno.get();
    }

    private static Map<String, String> todasLasVariables() {
        var v = new LinkedHashMap<String, String>();
        OBLIGATORIAS.keySet().forEach(k -> v.put(k, "valor-de-" + k));
        return v;
    }

    // ── Sin valores por defecto para secretos y credenciales ─────────────────────────────────────

    @Test
    void perfilDemoNoTieneDefaultsEnPropiedadesSensibles() throws Exception {
        var content = yml("application-demo.yml");

        assertThat(content).doesNotContain("${JWT_SECRET:")
                .doesNotContain("${ADMIN_PASSWORD_HASH:")
                .doesNotContain("${VIEWER_PASSWORD_HASH:");
    }

    @Test
    void ningunPlaceholderDelPerfilDemoLlevaDefaultSalvoLosQueNoSonSecretos() throws Exception {
        var conDefault = Pattern.compile("\\$\\{([A-Z0-9_]+):").matcher(yml("application-demo.yml"))
                .results().map(m -> m.group(1)).toList();

        assertThat(conDefault).isNotEmpty().allMatch(CON_DEFAULT_PERMITIDO::contains);
    }

    @Test
    void sinNingunaVariableNoSeResuelveNingunaDeLasObligatorias() {
        var env = entorno("demo", Map.of());

        OBLIGATORIAS.forEach((variable, propiedad) ->
                assertThatThrownBy(() -> env.getRequiredProperty(propiedad))
                        .as(propiedad).isInstanceOf(IllegalArgumentException.class).hasMessageContaining(variable));
    }

    @Test
    void siFaltaUnaSolaVariableObligatoriaNoSeResuelveSuPropiedad() {
        OBLIGATORIAS.forEach((faltante, propiedad) -> {
            var variables = todasLasVariables();
            variables.remove(faltante);
            var env = entorno("demo", variables);

            assertThatThrownBy(() -> env.getRequiredProperty(propiedad))
                    .as("sin " + faltante).hasMessageContaining(faltante);
            OBLIGATORIAS.forEach((otra, otraPropiedad) -> {
                if (!otra.equals(faltante)) assertThat(env.getRequiredProperty(otraPropiedad)).isEqualTo("valor-de-" + otra);
            });
        });
    }

    @Test
    void conTodasLasVariablesSeResuelvenConSuValor() {
        var env = entorno("demo", todasLasVariables());

        OBLIGATORIAS.forEach((variable, propiedad) ->
                assertThat(env.getRequiredProperty(propiedad)).as(propiedad).isEqualTo("valor-de-" + variable));
    }

    // ── Lo que fija el perfil ────────────────────────────────────────────────────────────────────

    @Test
    void elPerfilFijaElPoolElEsquemaYLaConfiguracionDeKafkaSsl() {
        var env = entorno("demo", todasLasVariables());

        assertThat(env.getRequiredProperty("spring.datasource.hikari.maximum-pool-size", Integer.class)).isEqualTo(5);
        assertThat(env.getRequiredProperty("spring.datasource.hikari.connection-timeout", Integer.class)).isEqualTo(5000);
        assertThat(env.getRequiredProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("none");
        assertThat(env.getRequiredProperty("spring.kafka.security.protocol")).isEqualTo("SSL");
        assertThat(env.getRequiredProperty("spring.kafka.ssl.bundle")).isEqualTo("kafka");
        assertThat(env.getRequiredProperty("spring.jmx.enabled", Boolean.class)).isFalse();
    }

    @Test
    void elBundlePemLeeLosSecretFilesDeRenderPorDefecto() {
        var env = entorno("demo", todasLasVariables());
        var bundle = "spring.ssl.bundle.pem.kafka.";

        assertThat(env.getRequiredProperty(bundle + "truststore.certificate")).isEqualTo("file:/etc/secrets/ca.pem");
        assertThat(env.getRequiredProperty(bundle + "keystore.certificate")).isEqualTo("file:/etc/secrets/service.cert");
        assertThat(env.getRequiredProperty(bundle + "keystore.private-key")).isEqualTo("file:/etc/secrets/service.key");
    }

    @Test
    void elContenidoDeLosCertificadosSePuedePasarPorVariableEnVezDeFichero() {
        var variables = todasLasVariables();
        variables.put("KAFKA_CA", "base64:Q0E=");
        variables.put("KAFKA_CERT", "base64:Q0VSVA==");
        variables.put("KAFKA_KEY", "base64:S0VZ");
        var env = entorno("demo", variables);
        var bundle = "spring.ssl.bundle.pem.kafka.";

        assertThat(env.getRequiredProperty(bundle + "truststore.certificate")).isEqualTo("base64:Q0E=");
        assertThat(env.getRequiredProperty(bundle + "keystore.certificate")).isEqualTo("base64:Q0VSVA==");
        assertThat(env.getRequiredProperty(bundle + "keystore.private-key")).isEqualTo("base64:S0VZ");
    }

    @Test
    void laAplicacionEscuchaEnElPortDeRenderYPorDefectoEn8080() {
        assertThat(entorno("demo", todasLasVariables()).getRequiredProperty("server.port")).isEqualTo("8080");

        var conPort = todasLasVariables();
        conPort.put("PORT", "10000");
        assertThat(entorno("demo", conPort).getRequiredProperty("server.port")).isEqualTo("10000");
    }

    @Test
    void losHilosDeTomcatEstanAcotadosParaElPlanGratuito() {
        assertThat(entorno("demo", todasLasVariables()).getRequiredProperty("server.tomcat.threads.max", Integer.class))
                .isEqualTo(25);
    }

    // ── Proxies de confianza (M-3) ───────────────────────────────────────────────────────────────

    @Test
    void losProxiesDeConfianzaPorDefectoSonLosDeTomcatExplicitos() {
        var env = entorno("demo", todasLasVariables());

        assertThat(env.getRequiredProperty("server.tomcat.remoteip.internal-proxies"))
                .isEqualTo(new RemoteIpValve().getInternalProxies());
    }

    @Test
    void losProxiesDeConfianzaSePuedenCambiarConUnaVariable() {
        var variables = todasLasVariables();
        variables.put("REMOTE_IP_INTERNAL_PROXIES", "10.1.2.3/32");

        assertThat(entorno("demo", variables).getRequiredProperty("server.tomcat.remoteip.internal-proxies"))
                .isEqualTo("10.1.2.3/32");
    }

    @Test
    void elReenvioDeCabecerasEstaActivoEnTodosLosPerfiles() {
        assertThat(entorno(null, Map.of()).getRequiredProperty("server.forward-headers-strategy")).isEqualTo("native");
        assertThat(entorno("demo", todasLasVariables()).getRequiredProperty("server.forward-headers-strategy"))
                .isEqualTo("native");
    }

    // ── La imagen de Docker (B-8) ────────────────────────────────────────────────────────────────

    private static String dockerfile() throws Exception {
        return Files.readString(Path.of("Dockerfile"), StandardCharsets.UTF_8);
    }

    @Test
    void laImagenNoCorreComoRootYLasBasesVanFijadasPorDigest() throws Exception {
        var dockerfile = dockerfile();

        assertThat(dockerfile).contains("USER 10001:10001").doesNotContain("USER root");
        // El código en /app es de root: el usuario de la aplicación no puede modificarlo (B-3 de la auditoría de T21).
        assertThat(dockerfile).doesNotContain("--chown").contains("adduser -S -H");
        var froms = dockerfile.lines().filter(l -> l.startsWith("FROM ")).toList();
        assertThat(froms).hasSize(2).allMatch(l -> l.contains("@sha256:"));
    }

    @Test
    void laImagenArrancaConElPerfilDemoYLaMemoriaDelPlanGratuito() throws Exception {
        var dockerfile = dockerfile();

        assertThat(dockerfile).contains("SPRING_PROFILES_ACTIVE=demo").contains("-Xmx350m");
        assertThat(dockerfile).as("compila con el wrapper de Maven").contains("./mvnw");
    }

    @Test
    void laCadenaDeSuministroDelBuildSeVerifica() throws Exception {
        var wrapper = Files.readString(Path.of(".mvn/wrapper/maven-wrapper.properties"), StandardCharsets.UTF_8);
        var suma = wrapper.lines().filter(l -> l.startsWith("distributionSha256Sum=")).findFirst().orElse("");

        assertThat(suma).as("suma SHA-256 del zip de Maven").matches("distributionSha256Sum=[0-9a-f]{64}");
        assertThat(wrapper).contains("distributionUrl=https://");
        var dockerfile = dockerfile();
        assertThat(dockerfile).contains("./mvnw -q -B -C dependency:go-offline").contains("./mvnw -q -B -C -Dmaven.test.skip=true package");
    }

    @Test
    void elContextoDeDockerNoIncluyeSecretosNiCertificados() throws Exception {
        var dockerignore = Files.readAllLines(Path.of(".dockerignore"));

        assertThat(dockerignore).contains(".env", "*.pem", "*.key", "*.jks", "*.p12", "target");
        assertThatCode(() -> dockerignore.size()).doesNotThrowAnyException();
    }
}
