package com.fran.ppa.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class DemoProfileConfigTest {

    @Test
    void perfilDemoNoTieneDefaultsEnPropiedadesSensibles() throws Exception {
        try (var is = DemoProfileConfigTest.class.getClassLoader()
                .getResourceAsStream("application-demo.yml")) {
            assertThat(is).as("application-demo.yml debe existir en el classpath").isNotNull();
            var content = new String(is.readAllBytes(), StandardCharsets.UTF_8);

            assertThat(content).doesNotContain("${JWT_SECRET:")
                    .doesNotContain("${ADMIN_PASSWORD_HASH:")
                    .doesNotContain("${VIEWER_PASSWORD_HASH:");
        }
    }
}
