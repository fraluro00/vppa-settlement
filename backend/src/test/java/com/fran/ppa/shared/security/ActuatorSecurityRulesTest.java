package com.fran.ppa.shared.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fran.ppa.shared.config.ClockConfig;
import com.fran.ppa.shared.web.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Qué rutas de /actuator son públicas: solo las sondas de salud. El resto exige token. */
@WebMvcTest(ActuatorSecurityRulesTest.RutasDeActuator.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, InMemoryUserConfig.class, AuthService.class,
        LoginRateLimiter.class, ClockConfig.class, ActuatorSecurityRulesTest.RutasDeActuator.class})
class ActuatorSecurityRulesTest {

    /** Rutas de prueba con las mismas URL que expone Actuator: lo que se comprueba son las reglas de seguridad. */
    @RestController
    static class RutasDeActuator {
        @GetMapping(value = {"/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness",
                "/actuator/health/db", "/actuator/info", "/actuator/env", "/actuator/healthz",
                "/actuator/health-extra"}, produces = MediaType.APPLICATION_JSON_VALUE)
        String respuesta() {
            return "{\"status\":\"UP\"}";
        }
    }

    @Autowired MockMvc mvc;

    @Test
    void lasSondasDeSaludSonPublicasSinToken() throws Exception {
        for (var ruta : new String[] {"/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness"}) {
            mvc.perform(get(ruta)).andExpect(status().isOk());
        }
    }

    @Test
    void laSondaDeUnComponenteTambienPasaElFiltroDeSeguridad() throws Exception {
        // Que no pida token no significa que anónimo vea el componente: Actuator oculta los componentes sin ADMIN.
        mvc.perform(get("/actuator/health/db")).andExpect(status().isOk());
    }

    @Test
    void elRestoDeActuatorExigeToken() throws Exception {
        for (var ruta : new String[] {"/actuator/info", "/actuator/env"}) {
            mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void rutasQueSoloSeParecenALasDeSaludNoSonPublicas() throws Exception {
        for (var ruta : new String[] {"/actuator/healthz", "/actuator/health-extra"}) {
            mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void conTokenSeAccedeATodo() throws Exception {
        for (var ruta : new String[] {"/actuator/info", "/actuator/health/readiness"}) {
            mvc.perform(get(ruta).with(jwt().authorities(new SimpleGrantedAuthority("ROLE_VIEWER"))))
                    .andExpect(status().isOk());
        }
    }
}
