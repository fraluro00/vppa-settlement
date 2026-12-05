package com.fran.ppa.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;

/**
 * Sobre el jar ya construido (Failsafe corre después de package): los valores de desarrollo no van dentro. Si
 * application-local.yml estuviera en el jar, un SPRING_PROFILES_ACTIVE=local en la nube arrancaría con el secreto JWT
 * público (B-2 de la auditoría de T21). El perfil local solo existe en target/classes, de donde lo leen spring-boot:run,
 * el IDE y los tests.
 */
class JarSinPerfilLocalIT {

    private static final String CLASES = "BOOT-INF/classes/";
    private static final List<String> VALORES_DE_DESARROLLO =
            List.of("dev-secret", "$2y$10$", "localhost:55432", "localhost:9092", "localhost:4200");

    private static Path jar() throws IOException {
        try (var ficheros = Files.list(Path.of("target"))) {
            return ficheros
                    .filter(p -> p.getFileName().toString().matches("ppa-settlement-.*\\.jar"))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("No hay jar en target/: este test corre tras package (./mvnw verify)"));
        }
    }

    private static List<String> entradas() throws Exception {
        try (var zip = new ZipFile(jar().toFile())) {
            return zip.stream().map(e -> e.getName()).toList();
        }
    }

    @Test
    void elJarNoLlevaApplicationLocalEnNingunaRuta() throws Exception {
        assertThat(entradas()).noneMatch(nombre -> nombre.endsWith("application-local.yml"));
    }

    @Test
    void elJarLlevaLosPerfilesBaseYDemo() throws Exception {
        assertThat(entradas()).contains(CLASES + "application.yml", CLASES + "application-demo.yml");
    }

    @Test
    void ningunFicheroDeConfiguracionDelJarLlevaValoresDeDesarrollo() throws Exception {
        try (var zip = new ZipFile(jar().toFile())) {
            var configuracion = zip.stream()
                    .filter(e -> e.getName().startsWith(CLASES))
                    .filter(e -> e.getName().matches(".*\\.(yml|yaml|properties)$"))
                    .toList();
            assertThat(configuracion).isNotEmpty();
            for (var entrada : configuracion) {
                var texto = new String(zip.getInputStream(entrada).readAllBytes(), StandardCharsets.UTF_8);
                for (var valor : VALORES_DE_DESARROLLO) {
                    assertThat(texto).as(entrada.getName() + " no debe contener «" + valor + "»").doesNotContain(valor);
                }
            }
        }
    }

    @Test
    void elJarNoActivaNingunPerfil() throws Exception {
        try (var zip = new ZipFile(jar().toFile())) {
            for (var entrada : zip.stream().filter(e -> e.getName().startsWith(CLASES + "application")).toList()) {
                var texto = new String(zip.getInputStream(entrada).readAllBytes(), StandardCharsets.UTF_8);
                assertThat(texto).as(entrada.getName()).doesNotContain("spring.profiles.active")
                        .doesNotContain("profiles:\n    active");
            }
        }
    }
}
