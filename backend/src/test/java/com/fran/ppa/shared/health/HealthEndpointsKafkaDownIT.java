package com.fran.ppa.shared.health;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fran.ppa.shared.kafka.AbstractKafkaIT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Con Kafka caído, readiness falla (503) pero liveness sigue UP: Render no reiniciaría la aplicación. */
@AutoConfigureMockMvc
class HealthEndpointsKafkaDownIT extends AbstractKafkaIT {

    @MockitoBean(name = "kafkaHealthIndicator") HealthIndicator kafka;

    @Autowired MockMvc mvc;

    @BeforeEach
    void kafkaCaido() {
        when(kafka.health()).thenReturn(Health.down().withDetail("error", "simulado").build());
        when(kafka.health(anyBoolean())).thenCallRealMethod();
    }

    @Test
    void conKafkaCaidoReadinessDevuelve503() throws Exception {
        mvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DOWN"));
    }

    @Test
    void conKafkaCaidoElErrorAnonimoNoRevelaComponentesNiDetalles() throws Exception {
        for (var ruta : new String[] {"/actuator/health/readiness", "/actuator/health"}) {
            mvc.perform(get(ruta))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.components").doesNotExist())
                    .andExpect(jsonPath("$.details").doesNotExist())
                    .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("simulado"))));
        }
    }

    @Test
    void conKafkaCaidoLivenessSigueEnUp() throws Exception {
        mvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void conKafkaCaidoLaSondaGeneralTambienFalla() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isServiceUnavailable());
    }
}
