package com.fran.ppa.notifications.infrastructure;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.task.ThreadPoolTaskSchedulerBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * Planificadores de la aplicación: uno propio, con varios hilos, para el latido del stream SSE, y el
 * de siempre para el resto de tareas (la ingesta diaria de precios).
 */
@Configuration
class SseHeartbeatConfig {

    static final String HEARTBEAT_SCHEDULER = "sseHeartbeatScheduler";

    /**
     * El planificador por defecto. Spring Boot solo crea el suyo si no hay ningún otro TaskScheduler; al
     * declarar el del latido hay que declararlo aquí para que {@code @Scheduled} sin {@code scheduler}
     * (como la ingesta de precios) siga usándolo y no acabe en el pool del latido.
     */
    @Bean(name = "taskScheduler")
    ThreadPoolTaskScheduler taskScheduler(ObjectProvider<ThreadPoolTaskSchedulerBuilder> builder) {
        return builder.getIfAvailable(ThreadPoolTaskSchedulerBuilder::new).build();
    }

    /** Pool propio: un cliente lento o atascado al escribir no retrasa las demás tareas programadas. */
    @Bean(name = HEARTBEAT_SCHEDULER)
    ThreadPoolTaskScheduler sseHeartbeatScheduler(@Value("${app.sse.heartbeat-pool-size:4}") int poolSize) {
        var scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(poolSize);
        scheduler.setThreadNamePrefix("sse-heartbeat-");
        return scheduler;
    }
}
