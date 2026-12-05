package com.fran.ppa.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fran.ppa.PpaSettlementApplication;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * Los valores de desarrollo (secreto JWT, hashes de admin/viewer, base de datos del compose, localhost) solo existen en
 * el perfil local. El application.yml base no tiene ninguno: sin perfil local ni demo, y sin variables, la aplicación
 * no arranca, así que no se puede levantar en la nube con el secreto público (B-3 de T10, cerrado en T21).
 */
class ProfilesConfigTest {

    /** Las propiedades obligatorias en todos los perfiles y la variable de entorno que las rellena. */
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

    private static String recurso(String nombre) throws Exception {
        try (var is = ProfilesConfigTest.class.getClassLoader().getResourceAsStream(nombre)) {
            assertThat(is).as(nombre).isNotNull();
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** El entorno del perfil indicado (null = ninguno), sin las variables ni las propiedades del sistema de quien ejecuta el test. */
    private static ConfigurableEnvironment entorno(String perfil, Map<String, String> variables) {
        var entorno = new AtomicReference<ConfigurableEnvironment>();
        var runner = new ApplicationContextRunner()
                .withInitializer(ctx -> {
                    ctx.getEnvironment().getPropertySources().remove("systemEnvironment");
                    ctx.getEnvironment().getPropertySources().remove("systemProperties");
                })
                .withInitializer(new ConfigDataApplicationContextInitializer());
        if (perfil != null) runner = runner.withPropertyValues("spring.profiles.active=" + perfil);
        runner = runner.withPropertyValues(
                variables.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).toArray(String[]::new));
        runner.run(ctx -> entorno.set(ctx.getEnvironment()));
        return entorno.get();
    }

    // ── El application.yml base no tiene valores de desarrollo ───────────────────────────────────

    @Test
    void elApplicationYmlBaseNoTieneNingunValorDeDesarrollo() throws Exception {
        var base = recurso("application.yml");

        assertThat(base).doesNotContain("dev-secret").doesNotContain("$2y$10$").doesNotContain("localhost")
                .doesNotContain(":ppa}");
    }

    @Test
    void lasPropiedadesObligatoriasDelBaseNoLlevanDefault() throws Exception {
        var base = recurso("application.yml");

        OBLIGATORIAS.keySet().forEach(variable -> {
            assertThat(base).as(variable).contains("${" + variable + "}").doesNotContain("${" + variable + ":");
        });
    }

    @Test
    void losValoresDeDesarrolloEstanEnElPerfilLocal() throws Exception {
        var local = recurso("application-local.yml");

        assertThat(local).contains("dev-secret").contains("$2y$10$").contains("localhost:55432").contains("localhost:9092")
                .contains("localhost:4200");
    }

    // ── Sin perfil, nada se resuelve ─────────────────────────────────────────────────────────────

    @Test
    void sinPerfilNiVariablesNoSeResuelveNingunaPropiedadObligatoria() {
        var env = entorno(null, Map.of());

        OBLIGATORIAS.forEach((variable, propiedad) ->
                assertThatThrownBy(() -> env.getRequiredProperty(propiedad)).as(propiedad)
                        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining(variable));
    }

    @Test
    void sinPerfilNiVariablesLaAplicacionNoArranca() {
        // Se arranca la aplicación entera (sin servidor web) con el perfil vacío; la línea de comandos manda sobre el perfil
        // local que Surefire fija para los tests. El Binder deja literal un placeholder sin resolver, así que falla al
        // crear el DataSource ('url' must start with "jdbc"), antes de abrir ninguna conexión ni cargar ningún secreto.
        assertThatThrownBy(() -> new SpringApplicationBuilder(PpaSettlementApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.profiles.active=", "--spring.main.banner-mode=off"))
                .isInstanceOf(BeanCreationException.class)
                .hasStackTraceContaining("dataSource");
    }

    @Test
    void conSoloAlgunasVariablesSigueFaltandoElResto() {
        var env = entorno(null, Map.of("DB_URL", "jdbc:postgresql://x/y", "JWT_SECRET", "s"));

        assertThat(env.getRequiredProperty("spring.datasource.url")).isEqualTo("jdbc:postgresql://x/y");
        assertThatThrownBy(() -> env.getRequiredProperty("spring.datasource.password")).hasMessageContaining("DB_PASSWORD");
        assertThatThrownBy(() -> env.getRequiredProperty("app.security.admin-password-hash"))
                .hasMessageContaining("ADMIN_PASSWORD_HASH");
    }

    // ── El perfil local ──────────────────────────────────────────────────────────────────────────

    @Test
    void elPerfilLocalResuelveLosValoresDeDesarrollo() {
        var env = entorno("local", Map.of());

        assertThat(env.getRequiredProperty("app.security.jwt-secret")).isEqualTo(SecurityConfig.DEV_JWT_SECRET);
        assertThat(env.getRequiredProperty("spring.datasource.url")).isEqualTo("jdbc:postgresql://localhost:55432/ppa");
        assertThat(env.getRequiredProperty("spring.datasource.username")).isEqualTo("ppa");
        assertThat(env.getRequiredProperty("spring.kafka.bootstrap-servers")).isEqualTo("localhost:9092");
        assertThat(env.getRequiredProperty("app.cors.allowed-origins")).isEqualTo("http://localhost:4200");
        assertThat(env.getRequiredProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
    }

    @Test
    void losHashesDeDesarrolloSonLosDeAdminYViewer() {
        var env = entorno("local", Map.of());
        var bcrypt = new BCryptPasswordEncoder();

        assertThat(bcrypt.matches("admin", env.getRequiredProperty("app.security.admin-password-hash"))).isTrue();
        assertThat(bcrypt.matches("viewer", env.getRequiredProperty("app.security.viewer-password-hash"))).isTrue();
        assertThat(bcrypt.matches("otra", env.getRequiredProperty("app.security.admin-password-hash"))).isFalse();
    }

    @Test
    void enLocalCadaValorSigueSiendoSobrescribiblePorSuVariable() {
        var env = entorno("local", Map.of("JWT_SECRET", "otro-secreto", "DB_URL", "jdbc:postgresql://otra/bd"));

        assertThat(env.getRequiredProperty("app.security.jwt-secret")).isEqualTo("otro-secreto");
        assertThat(env.getRequiredProperty("spring.datasource.url")).isEqualTo("jdbc:postgresql://otra/bd");
    }

    @Test
    void conElPerfilDemoNoSeUsaNingunValorDeDesarrolloAunqueFalteUnaVariable() {
        var variables = new LinkedHashMap<String, String>();
        OBLIGATORIAS.keySet().forEach(k -> variables.put(k, "valor-de-" + k));
        variables.remove("JWT_SECRET");
        var env = entorno("demo", variables);

        assertThatThrownBy(() -> env.getRequiredProperty("app.security.jwt-secret")).hasMessageContaining("JWT_SECRET");
    }

    // ── La activación del perfil local no va dentro del jar ──────────────────────────────────────

    @Test
    void ningunFicheroDeConfiguracionEmpaquetadoActivaOIncluyePerfiles() throws Exception {
        // Si algún application*.yml del jar fijara spring.profiles.active (o default, include o group) con «local», la
        // aplicación arrancaría con el secreto público aunque en Render faltara el perfil demo (B-2). El perfil local lo
        // activan solo el plugin de Spring Boot (spring-boot.run.profiles del pom) y Surefire/Failsafe.
        var loader = new org.springframework.boot.env.YamlPropertySourceLoader();
        for (var nombre : new String[] {"application.yml", "application-demo.yml", "application-local.yml"}) {
            var fuentes = loader.load(nombre, new org.springframework.core.io.ClassPathResource(nombre));
            assertThat(fuentes).as(nombre).isNotEmpty();
            for (var fuente : fuentes) {
                for (var clave : ((org.springframework.core.env.EnumerablePropertySource<?>) fuente).getPropertyNames()) {
                    assertThat(clave).as(nombre + ": " + clave).doesNotStartWith("spring.profiles.");
                }
            }
        }
    }

    @Test
    void elJarNoLlevaOtrosFicherosDeConfiguracionQuePudieranActivarPerfiles() throws Exception {
        var recursos = new org.springframework.core.io.support.PathMatchingResourcePatternResolver();

        assertThat(recursos.getResources("classpath*:/application*.properties")).isEmpty();
        assertThat(recursos.getResources("classpath*:/application*.yaml")).isEmpty();
        assertThat(recursos.getResources("classpath*:/bootstrap*")).isEmpty();
    }

    @Test
    void losTestsSeEjecutanConElPerfilLocal() {
        // Surefire y Failsafe lo activan (pom.xml): los tests con el contexto de Spring usan los valores de desarrollo.
        assertThat(System.getProperty("spring.profiles.active")).isEqualTo("local");
    }
}
