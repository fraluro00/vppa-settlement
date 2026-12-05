package com.fran.ppa.shared.health;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fran.ppa.shared.kafka.AbstractKafkaIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.health.actuate.endpoint.HealthEndpointGroups;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

/** Las sondas con la aplicación entera (PostgreSQL y Kafka reales): qué incluye cada una y qué se ve sin token. */
@AutoConfigureMockMvc
class HealthEndpointsIT extends AbstractKafkaIT {

    @Autowired MockMvc mvc;
    @Autowired HealthEndpointGroups grupos;
    @Autowired org.springframework.context.ApplicationContext contexto;

    @Test
    void laSondaDeLaBaseDeDatosEsLaPropiaConCacheYNoLaDeBoot() {
        assertThat(contexto.containsBean("dbHealthIndicator")).isTrue();
        assertThat(contexto.getBean("dbHealthIndicator")).isInstanceOf(CachingHealthIndicator.class);
        assertThat(contexto.containsBean("dbHealthContributor")).as("la de Boot, sin caché, está desactivada").isFalse();
    }

    @Test
    void livenessNoDependeDeNadaExterno() {
        var liveness = grupos.get("liveness");

        assertThat(liveness.isMember("livenessState")).isTrue();
        assertThat(liveness.isMember("db")).isFalse();
        assertThat(liveness.isMember("kafka")).isFalse();
    }

    @Test
    void readinessIncluyeLaBaseDeDatosYKafka() {
        var readiness = grupos.get("readiness");

        assertThat(readiness.isMember("readinessState")).isTrue();
        assertThat(readiness.isMember("db")).isTrue();
        assertThat(readiness.isMember("kafka")).isTrue();
    }

    @Test
    void livenessEsPublicaYSoloDaElEstado() throws Exception {
        mvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist())
                .andExpect(jsonPath("$.details").doesNotExist());
    }

    @Test
    void readinessEsPublicaYSoloDaElEstadoSinDetalles() throws Exception {
        mvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    void lasSondasNoRevelanComponentesNiAUnViewer() throws Exception {
        mvc.perform(get("/actuator/health/readiness").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_VIEWER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    void unAdminVeLosComponentesDeReadinessConSuEstado() throws Exception {
        mvc.perform(get("/actuator/health/readiness").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.db.status").value("UP"))
                .andExpect(jsonPath("$.components.kafka.status").value("UP"))
                .andExpect(jsonPath("$.components.kafka.details.nodes").value(1));
    }

    @Test
    void elComponenteSueltoNoSeVeSinSerAdmin() throws Exception {
        mvc.perform(get("/actuator/health/db")).andExpect(status().is(not(200)));
        mvc.perform(get("/actuator/health/kafka")).andExpect(status().is(not(200)));
    }

    @Test
    void elComponenteSueltoLoVeUnAdmin() throws Exception {
        mvc.perform(get("/actuator/health/kafka").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void laSondaGeneralTambienEsPublicaYSoloDaElEstado() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
    }
}
