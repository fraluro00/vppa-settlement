package com.fran.ppa.notifications.infrastructure;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.task.ThreadPoolTaskExecutorBuilder;
import org.springframework.boot.task.ThreadPoolTaskSchedulerBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * Ejecutores de la aplicación: un planificador propio, con varios hilos, para el latido del stream SSE y el
 * cierre de los streams expulsados, y los de siempre para el resto (la ingesta diaria de precios y el
 * ejecutor por defecto).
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

    /**
     * El ejecutor por defecto, con el nombre y el alias que le da Spring Boot. Boot solo crea el suyo si no hay
     * ningún otro {@code Executor}, y el planificador del latido lo es: sin esta declaración desaparecía
     * {@code applicationTaskExecutor}, el que usan el procesamiento asíncrono de MVC y el arranque diferido de
     * JPA ({@code spring.data.jpa.repositories.bootstrap-mode=deferred}, que sin él no arrancaba).
     * Respeta {@code spring.task.execution.*}.
     */
    @Bean(name = {"applicationTaskExecutor", "taskExecutor"})
    ThreadPoolTaskExecutor applicationTaskExecutor(ObjectProvider<ThreadPoolTaskExecutorBuilder> builder) {
        return builder.getIfAvailable(ThreadPoolTaskExecutorBuilder::new).build();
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
