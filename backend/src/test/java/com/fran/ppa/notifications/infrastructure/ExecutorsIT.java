package com.fran.ppa.notifications.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.fran.ppa.shared.kafka.AbstractKafkaIT;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * Con la aplicación entera: el planificador del latido (que es un Executor) no desplaza al ejecutor por defecto
 * de Spring Boot. Sin él no había {@code applicationTaskExecutor}: lo usan el procesamiento asíncrono de MVC y el
 * arranque diferido de JPA.
 */
class ExecutorsIT extends AbstractKafkaIT {

    @Autowired ApplicationContext contexto;

    @Test
    void existeElEjecutorPorDefectoDeBootConSuPrefijoDeHilos() throws Exception {
        var executor = contexto.getBean("applicationTaskExecutor", ThreadPoolTaskExecutor.class);

        assertThat(executor.getThreadNamePrefix()).isEqualTo("task-"); // lo configura Boot (spring.task.execution)
        assertThat(executor.submit(() -> Thread.currentThread().getName()).get(5, TimeUnit.SECONDS))
                .startsWith("task-");
    }

    @Test
    void cadaEjecutorTieneSuPropioPool() {
        var porDefecto = contexto.getBean("applicationTaskExecutor");
        var latido = contexto.getBean("sseHeartbeatScheduler", ThreadPoolTaskScheduler.class);
        var tareas = contexto.getBean("taskScheduler", ThreadPoolTaskScheduler.class);

        assertThat(porDefecto).isNotSameAs(latido).isNotSameAs(tareas);
        assertThat(latido).isNotSameAs(tareas);
        assertThat(contexto.getBeansOfType(ThreadPoolTaskExecutor.class)).containsOnlyKeys("applicationTaskExecutor");
    }
}
