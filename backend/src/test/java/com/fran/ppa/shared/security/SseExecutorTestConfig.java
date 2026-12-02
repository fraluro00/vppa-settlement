package com.fran.ppa.shared.security;

import java.util.concurrent.Executor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * El controlador del stream SSE recibe el ejecutor del latido para cerrar los streams expulsados. Los
 * {@code @WebMvcTest} que lo cargan no tienen la configuración de notificaciones: aquí, uno que ejecuta en el acto.
 */
@TestConfiguration
class SseExecutorTestConfig {

    @Bean(name = "sseHeartbeatScheduler")
    Executor sseHeartbeatScheduler() {
        return Runnable::run;
    }
}
