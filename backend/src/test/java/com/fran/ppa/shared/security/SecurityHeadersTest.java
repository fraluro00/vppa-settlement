package com.fran.ppa.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fran.ppa.notifications.infrastructure.NotificationStreamController;
import com.fran.ppa.shared.config.ClockConfig;
import com.fran.ppa.shared.web.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Las cabeceras de seguridad salen en todas las respuestas de la API, también en las de error. */
@WebMvcTest({AuthController.class, NotificationStreamController.class, SecurityHeadersTest.RutasDeApoyo.class})
@Import({SecurityConfig.class, GlobalExceptionHandler.class, InMemoryUserConfig.class, AuthService.class,
        LoginRateLimiter.class, ClockConfig.class, SecurityHeadersTest.RutasDeApoyo.class,
        SseExecutorTestConfig.class})
class SecurityHeadersTest {

    /** Respuestas de prueba: un recurso autenticado, uno solo de ADMIN y las rutas públicas de Swagger. */
    @RestController
    static class RutasDeApoyo {

        @GetMapping(value = "/api/v1/prueba", produces = MediaType.APPLICATION_JSON_VALUE)
        String recurso() {
            return "{\"ok\":true}";
        }

        @PostMapping("/api/v1/prueba")
        String escritura() {
            return "{\"ok\":true}";
        }

        @GetMapping(value = {"/swagger-ui/index.html", "/swagger-ui.html"}, produces = MediaType.TEXT_HTML_VALUE)
        String swaggerUi() {
            return "<html></html>";
        }

        @GetMapping(value = "/v3/api-docs", produces = MediaType.APPLICATION_JSON_VALUE)
        String apiDocs() {
            return "{\"openapi\":\"3.1.0\"}";
        }
    }

    private static final SimpleGrantedAuthority ADMIN = new SimpleGrantedAuthority("ROLE_ADMIN");
    private static final SimpleGrantedAuthority VIEWER = new SimpleGrantedAuthority("ROLE_VIEWER");

    @Autowired MockMvc mvc;

    /** Las cabeceras que debe llevar cualquier respuesta de la API, sea cual sea su estado. */
    private static ResultActions conCabecerasDeApi(ResultActions result) throws Exception {
        return result
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("Content-Security-Policy", SecurityConfig.API_CSP))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(header().string("Pragma", "no-cache"))
                .andExpect(header().string("X-Frame-Options", "DENY"));
    }

    // ── Una prueba por cabecera y por tipo de respuesta ───────────────────────

    @Test
    void respuestaCorrectaDeUnRecursoLlevaLasCabeceras() throws Exception {
        conCabecerasDeApi(mvc.perform(get("/api/v1/prueba").with(jwt().authorities(VIEWER))))
                .andExpect(status().isOk());
    }

    @Test
    void loginCorrectoLlevaLasCabeceras() throws Exception {
        conCabecerasDeApi(mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin\"}")))
                .andExpect(status().isOk());
    }

    @Test
    void loginConCredencialesIncorrectasLlevaLasCabecerasYNoSeCachea() throws Exception {
        conCabecerasDeApi(mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"mal\"}")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void peticionInvalidaConUn400LlevaLasCabeceras() throws Exception {
        conCabecerasDeApi(mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void respuestaConUn401SinTokenLlevaLasCabeceras() throws Exception {
        conCabecerasDeApi(mvc.perform(get("/api/v1/prueba")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void respuestaConUn403LlevaLasCabeceras() throws Exception {
        conCabecerasDeApi(mvc.perform(post("/api/v1/prueba").with(jwt().authorities(VIEWER))))
                .andExpect(status().isForbidden());
    }

    @Test
    void elPreflightDeCorsLlevaLasCabeceras() throws Exception {
        conCabecerasDeApi(mvc.perform(options("/api/v1/prueba")
                        .header("Origin", "http://localhost:4200")
                        .header("Access-Control-Request-Method", "GET")))
                .andExpect(status().isOk());
    }

    @Test
    void elStreamDeAvisosLlevaLasCabeceras() throws Exception {
        conCabecerasDeApi(mvc.perform(get("/api/v1/notifications/stream")
                        .with(jwt().authorities(VIEWER))
                        .accept(MediaType.TEXT_EVENT_STREAM)))
                .andExpect(request().asyncStarted());
    }

    // ── Cache-Control: no-store donde hay credenciales o errores ──────────────

    @Test
    void lasRespuestasDelLoginYLosErroresDeAutorizacionNoSePuedenGuardarEnCache() throws Exception {
        for (var respuesta : new ResultActions[] {
                mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin\"}")),
                mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"mal\"}")),
                mvc.perform(get("/api/v1/prueba")),
                mvc.perform(post("/api/v1/prueba").with(jwt().authorities(VIEWER)))}) {
            respuesta.andExpect(header().string("Cache-Control", containsString("no-store")))
                    .andExpect(header().string("Expires", "0"));
        }
    }

    // ── 401 y 403 en UTF-8 ────────────────────────────────────────────────────

    @Test
    void los401Y403SeEscribenEnUtf8() throws Exception {
        mvc.perform(get("/api/v1/prueba"))
                .andExpect(header().string("Content-Type", containsString("application/problem+json")))
                .andExpect(header().string("Content-Type", containsString("UTF-8")));
        mvc.perform(post("/api/v1/prueba").with(jwt().authorities(VIEWER)))
                .andExpect(header().string("Content-Type", containsString("UTF-8")));
    }

    // ── Content-Security-Policy ───────────────────────────────────────────────

    @Test
    void laCspDeLaApiNoPermiteNadaYNoSePuedeEnmarcar() {
        assertThat(SecurityConfig.API_CSP)
                .contains("default-src 'none'")
                .contains("frame-ancestors 'none'")
                .contains("base-uri 'none'")
                .contains("form-action 'none'")
                .doesNotContain("unsafe");
    }

    @Test
    void laInterfazDeSwaggerLlevaLaCspDeSwaggerYNoLaDeLaApi() throws Exception {
        for (var ruta : new String[] {"/swagger-ui/index.html", "/swagger-ui.html"}) {
            mvc.perform(get(ruta))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Security-Policy", SecurityConfig.SWAGGER_CSP))
                    .andExpect(header().string("Content-Security-Policy", not(containsString("default-src 'none'"))))
                    // El resto de cabeceras también salen en Swagger.
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                    .andExpect(header().string("Referrer-Policy", "no-referrer"))
                    .andExpect(header().string("X-Frame-Options", "DENY"));
        }
    }

    @Test
    void laCspDeSwaggerSoloPermiteScriptsPropiosYNingunObjeto() {
        assertThat(SecurityConfig.SWAGGER_CSP)
                .contains("script-src 'self'")
                .contains("object-src 'none'")
                .contains("frame-ancestors 'none'")
                .doesNotContain("script-src 'self' 'unsafe")
                .doesNotContain("'unsafe-eval'");
    }

    @Test
    void elJsonDeLaEspecificacionLlevaLaCspEstrictaDeLaApi() throws Exception {
        conCabecerasDeApi(mvc.perform(get("/v3/api-docs"))).andExpect(status().isOk());
    }

    @Test
    void unaRutaCualquieraNoRecibeLaCspDeSwagger() throws Exception {
        mvc.perform(get("/api/v1/swagger-ui/falsa").with(jwt().authorities(ADMIN)))
                .andExpect(header().string("Content-Security-Policy", SecurityConfig.API_CSP));
    }
}
