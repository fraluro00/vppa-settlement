package com.fran.ppa.shared.health;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fran.ppa.shared.kafka.AbstractKafkaIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Lo que expone Actuator de verdad (aplicación entera, no un controlador de prueba): las sondas dan solo el estado
 * y los componentes solo a un ADMIN, y el resto de endpoints no existe o exige token.
 */
@AutoConfigureMockMvc
class ActuatorExposureIT extends AbstractKafkaIT {

    private static final RequestPostProcessor ADMIN = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    private static final RequestPostProcessor VIEWER = jwt().authorities(new SimpleGrantedAuthority("ROLE_VIEWER"));

    private static final String[] COMPONENTES = {
            "/actuator/health/db", "/actuator/health/kafka", "/actuator/health/readiness/db",
            "/actuator/health/readiness/kafka", "/actuator/health/liveness/livenessState"};

    /** No expuestos: no tienen ruta. Con token dan 404 (no hay recurso); sin token, 401 antes de llegar a buscarlo. */
    private static final String[] NO_EXPUESTOS = {
            "/actuator/env", "/actuator/heapdump", "/actuator/beans", "/actuator/threaddump", "/actuator/prometheus",
            "/actuator/metrics", "/actuator/loggers", "/actuator/mappings"};

    @Autowired MockMvc mvc;

    // ── Los componentes, solo para ADMIN ─────────────────────────────────────────────────────────

    @Test
    void sinTokenLasRutasDeComponenteNoExistenYNoDevuelvenNada() throws Exception {
        for (var ruta : COMPONENTES) {
            mvc.perform(get(ruta)).andExpect(status().isNotFound()).andExpect(content().string(""));
        }
    }

    @Test
    void unViewerTampocoVeLosComponentes() throws Exception {
        for (var ruta : COMPONENTES) {
            mvc.perform(get(ruta).with(VIEWER)).andExpect(status().isNotFound()).andExpect(content().string(""));
        }
    }

    @Test
    void unViewerEnLaRaizYEnLasSondasSoloVeElEstado() throws Exception {
        for (var ruta : new String[] {"/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness"}) {
            mvc.perform(get(ruta).with(VIEWER))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("UP"))
                    .andExpect(jsonPath("$.components").doesNotExist())
                    .andExpect(jsonPath("$.details").doesNotExist());
        }
    }

    @Test
    void unAdminVeLosComponentesDeReadinessPorSuRutaYNoLosDeLiveness() throws Exception {
        for (var ruta : new String[] {"/actuator/health/readiness/db", "/actuator/health/readiness/kafka"}) {
            mvc.perform(get(ruta).with(ADMIN)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"))
                    .andExpect(jsonPath("$.details").exists());
        }
        mvc.perform(get("/actuator/health/liveness/db").with(ADMIN)).andExpect(status().isNotFound());
        mvc.perform(get("/actuator/health/liveness/kafka").with(ADMIN)).andExpect(status().isNotFound());
    }

    @Test
    void losDetallesDeKafkaNoLlevanHostsNiRutasNiCredenciales() throws Exception {
        var cuerpo = mvc.perform(get("/actuator/health/kafka").with(ADMIN)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(cuerpo).contains("clusterId").contains("nodes")
                .doesNotContainIgnoringCase("password").doesNotContain("/etc/secrets").doesNotContain("localhost")
                .doesNotContain(".pem").doesNotContain("bootstrap");
    }

    // ── El resto de /actuator ────────────────────────────────────────────────────────────────────

    @Test
    void sinTokenTodoLoQueNoSeaSaludExigeAutenticacion() throws Exception {
        for (var ruta : NO_EXPUESTOS) mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/info")).andExpect(status().isUnauthorized());
    }

    @Test
    void losEndpointsPeligrososNoEstanExpuestosNiParaUnAdmin() throws Exception {
        for (var ruta : NO_EXPUESTOS) {
            mvc.perform(get(ruta).with(ADMIN)).andExpect(status().isNotFound());
            mvc.perform(get(ruta).with(VIEWER)).andExpect(status().isNotFound());
        }
    }

    @Test
    void conTokenSoloHayInfoVacioYElIndiceDeEnlaces() throws Exception {
        mvc.perform(get("/actuator/info").with(VIEWER)).andExpect(status().isOk()).andExpect(content().json("{}"));
        mvc.perform(get("/actuator/info").with(ADMIN)).andExpect(status().isOk()).andExpect(content().json("{}"));
        mvc.perform(get("/actuator").with(VIEWER)).andExpect(status().isOk())
                .andExpect(jsonPath("$._links.health").exists())
                .andExpect(jsonPath("$._links.env").doesNotExist())
                .andExpect(jsonPath("$._links.heapdump").doesNotExist());
    }
}
