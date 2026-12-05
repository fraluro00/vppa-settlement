package com.fran.ppa.notifications.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/** El latido se programa de verdad: en su propio planificador y sin quitarle el suyo al resto de tareas. */
@SpringJUnitConfig(SseHeartbeatSchedulingTest.Config.class)
@TestPropertySource(properties = {
        "app.sse.heartbeat-interval=PT0.05S",
        "app.sse.heartbeat-pool-size=3"
})
class SseHeartbeatSchedulingTest {

    @Configuration
    @EnableScheduling
    @Import({SseHeartbeatConfig.class, SseHeartbeat.class})
    static class Config {

        /** Una tarea cualquiera, sin planificador explícito, como la ingesta diaria de precios. */
        @Bean
        OtraTareaProgramada otraTarea() {
            return new OtraTareaProgramada();
        }
    }

    static class OtraTareaProgramada {
        final CopyOnWriteArraySet<String> hilos = new CopyOnWriteArraySet<>();
        final AtomicInteger ejecuciones = new AtomicInteger();

        @Scheduled(fixedDelay = 50)
        void tarea() {
            hilos.add(Thread.currentThread().getName());
            ejecuciones.incrementAndGet();
        }
    }

    @MockitoBean NotificationStreamController stream;
    @Autowired OtraTareaProgramada otraTarea;
    @Autowired ThreadPoolTaskScheduler sseHeartbeatScheduler;
    @Autowired ThreadPoolTaskScheduler taskScheduler;

    @Test
    void elLatidoSeEjecutaPeriodicamenteEnSuPropioPlanificador() {
        var hilos = new CopyOnWriteArraySet<String>();
        doAnswer(call -> hilos.add(Thread.currentThread().getName())).when(stream).heartbeat();

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                verify(stream, atLeast(3)).heartbeat());

        assertThat(hilos).isNotEmpty().allMatch(nombre -> nombre.startsWith("sse-heartbeat-"));
    }

    @Test
    void elPlanificadorDelLatidoTieneVariosHilosConfigurables() {
        assertThat(sseHeartbeatScheduler.getScheduledThreadPoolExecutor().getCorePoolSize()).isEqualTo(3);
    }

    @Test
    void lasDemasTareasSiguenEnElPlanificadorPorDefecto() {
        await().atMost(Duration.ofSeconds(5)).until(() -> otraTarea.ejecuciones.get() >= 3);

        assertThat(taskScheduler).isNotSameAs(sseHeartbeatScheduler);
        assertThat(otraTarea.hilos).isNotEmpty().noneMatch(nombre -> nombre.startsWith("sse-heartbeat-"));
        assertThat(taskScheduler.getScheduledThreadPoolExecutor().getCorePoolSize()).isEqualTo(1);
    }

    @Test
    void hayDosPlanificadoresYElPorDefectoSeLlamaTaskScheduler(@Autowired java.util.Map<String, TaskScheduler> todos) {
        assertThat(todos).containsOnlyKeys("taskScheduler", SseHeartbeatConfig.HEARTBEAT_SCHEDULER);
    }

    // ── El ejecutor por defecto no desaparece al declarar el planificador del latido ──────────────

    @Autowired ApplicationContext contexto;

    @Test
    void existeElEjecutorPorDefectoConElNombreYElAliasDeSpringBoot() {
        assertThat(contexto.getBean("applicationTaskExecutor")).isInstanceOf(ThreadPoolTaskExecutor.class);
        assertThat(contexto.getBean("taskExecutor")).isSameAs(contexto.getBean("applicationTaskExecutor"));
    }

    @Test
    void elEjecutorPorDefectoEsDistintoDelPlanificadorDelLatidoYDelPorDefectoDeLasTareas() {
        var porDefecto = contexto.getBean("applicationTaskExecutor");

        assertThat(porDefecto).isNotSameAs(sseHeartbeatScheduler).isNotSameAs(taskScheduler);
        assertThat(((ThreadPoolTaskExecutor) porDefecto).getThreadNamePrefix()).doesNotStartWith("sse-heartbeat-");
        assertThat(sseHeartbeatScheduler.getThreadNamePrefix()).isEqualTo("sse-heartbeat-");
    }

    @Test
    void soloHayUnEjecutorPorDefectoPorNombre() {
        assertThat(contexto.getBeansOfType(ThreadPoolTaskExecutor.class)).containsOnlyKeys("applicationTaskExecutor");
    }

    @Test
    void elEjecutorPorDefectoEjecutaTareas() throws Exception {
        var executor = contexto.getBean("applicationTaskExecutor", ThreadPoolTaskExecutor.class);

        var hilo = executor.submit(() -> Thread.currentThread().getName()).get(5, java.util.concurrent.TimeUnit.SECONDS);

        assertThat(hilo).as("no corre en el pool del latido").doesNotStartWith("sse-heartbeat-");
    }
}
