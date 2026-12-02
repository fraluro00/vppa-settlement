package com.fran.ppa.shared.security;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fran.ppa.shared.config.ClockConfig;
import com.fran.ppa.shared.config.OpenApiConfig;
import com.fran.ppa.shared.web.GlobalExceptionHandler;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springdoc.core.configuration.SpringDocConfiguration;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.core.properties.SwaggerUiConfigProperties;
import org.springdoc.core.properties.SwaggerUiOAuthProperties;
import org.springdoc.webmvc.core.configuration.SpringDocWebMvcConfiguration;
import org.springdoc.webmvc.ui.SwaggerConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** ADR 0007: Swagger UI y la especificación son públicas por defecto y SWAGGER_ENABLED=false las apaga. */
class SwaggerEnabledTest {

    @WebMvcTest(AuthController.class)
    @ImportAutoConfiguration({SpringDocConfiguration.class, SpringDocConfigProperties.class,
            SpringDocWebMvcConfiguration.class, SwaggerConfig.class, SwaggerUiConfigProperties.class,
            SwaggerUiOAuthProperties.class})
    @Import({SecurityConfig.class, GlobalExceptionHandler.class, InMemoryUserConfig.class, AuthService.class,
            LoginRateLimiter.class, ClockConfig.class, OpenApiConfig.class})
    abstract static class Base {
        @Autowired MockMvc mvc;
    }

    @Nested
    class PorDefecto extends Base {

        @Test
        void laEspecificacionEsPublicaYDescribeLaApi() throws Exception {
            mvc.perform(get("/v3/api-docs"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.paths['/api/v1/auth/login']").exists());
        }

        @Test
        void laEspecificacionEnYamlTambienEsPublica() throws Exception {
            mvc.perform(get("/v3/api-docs.yaml"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("/api/v1/auth/login")));
        }

        @Test
        void laEspecificacionPorGrupoSigueSiendoPublica() throws Exception {
            mvc.perform(get("/v3/api-docs/swagger-config")).andExpect(status().isOk());
        }

        @Test
        void laInterfazDeSwaggerEsPublicaSinToken() throws Exception {
            mvc.perform(get("/swagger-ui/index.html"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Security-Policy", containsString("script-src 'self'")));
        }
    }

    @Nested
    @TestPropertySource(properties = "SWAGGER_ENABLED=true")
    class ActivadoExplicitamente extends Base {

        @Test
        void laEspecificacionSigueDisponible() throws Exception {
            mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
        }
    }

    @Nested
    @TestPropertySource(properties = "SWAGGER_ENABLED=false")
    class Desactivado extends Base {

        @Test
        void laEspecificacionDevuelve404() throws Exception {
            mvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
        }

        @Test
        void laEspecificacionEnYamlDevuelve404() throws Exception {
            mvc.perform(get("/v3/api-docs.yaml")).andExpect(status().isNotFound());
        }

        @Test
        void laInterfazDeSwaggerDevuelve404() throws Exception {
            mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isNotFound());
            mvc.perform(get("/swagger-ui.html")).andExpect(status().isNotFound());
        }

        @Test
        void elRestoDeLaApiSigueProtegida() throws Exception {
            mvc.perform(get("/api/v1/contracts")).andExpect(status().isUnauthorized());
        }
    }
}
