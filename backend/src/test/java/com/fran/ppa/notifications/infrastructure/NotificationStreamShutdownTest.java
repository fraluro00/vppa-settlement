package com.fran.ppa.notifications.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.Principal;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.Shutdown;
import org.springframework.boot.web.server.servlet.context.AnnotationConfigServletWebServerApplicationContext;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.DefaultLifecycleProcessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

/**
 * Apagado real: Tomcat con apagado ordenado y un cliente HTTP conectado al stream. Sin completar los
 * emitters, el apagado ordenado espera a que termine la petición (hasta el timeout de la fase); un stream
 * SSE no termina solo, así que el cierre se quedaría esperando.
 */
class NotificationStreamShutdownTest {

    /** Lo que Spring esperaría con un stream abierto; el test exige que el cierre tarde mucho menos. */
    private static final long SHUTDOWN_PHASE_TIMEOUT_MS = 20_000;

    @Configuration
    @EnableWebMvc
    static class Config {

        @Bean
        TomcatServletWebServerFactory serverFactory() {
            var factory = new TomcatServletWebServerFactory(0);
            factory.setShutdown(Shutdown.GRACEFUL);
            return factory;
        }

        @Bean
        DispatcherServlet dispatcherServlet() {
            return new DispatcherServlet();
        }

        @Bean
        ServletRegistrationBean<DispatcherServlet> dispatcherRegistration(DispatcherServlet servlet) {
            return new ServletRegistrationBean<>(servlet, "/");
        }

        /** Sustituye a Spring Security: el controlador solo necesita un Authentication en la petición. */
        @Bean
        FilterRegistrationBean<OncePerRequestFilter> principalFilter() {
            var auth = new UsernamePasswordAuthenticationToken(
                    "viewer", "n/a", List.of(new SimpleGrantedAuthority("ROLE_VIEWER")));
            return new FilterRegistrationBean<>(new OncePerRequestFilter() {
                @Override
                protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                                FilterChain chain) throws ServletException, IOException {
                    chain.doFilter(new HttpServletRequestWrapper(request) {
                        @Override
                        public Principal getUserPrincipal() {
                            return auth;
                        }
                    }, response);
                }
            });
        }

        @Bean
        NotificationStreamController notificationStreamController() {
            return new NotificationStreamController(Runnable::run);
        }

        @Bean(name = "lifecycleProcessor")
        DefaultLifecycleProcessor lifecycleProcessor() {
            var processor = new DefaultLifecycleProcessor();
            processor.setTimeoutPerShutdownPhase(SHUTDOWN_PHASE_TIMEOUT_MS);
            return processor;
        }
    }

    @Test
    void elCierreNoEsperaALosStreamsAbiertosYElClienteVeElFinalEnSeguida() throws Exception {
        var context = new AnnotationConfigServletWebServerApplicationContext(Config.class);
        try {
            int port = context.getWebServer().getPort();
            var received = new CopyOnWriteArrayList<String>();
            var streamEnded = new CountDownLatch(1);

            HttpClient.newHttpClient()
                    .sendAsync(HttpRequest.newBuilder(
                                    URI.create("http://localhost:" + port + "/api/v1/notifications/stream"))
                            .header("Accept", "text/event-stream").build(),
                            HttpResponse.BodyHandlers.ofLines())
                    .thenAccept(response -> {
                        response.body().forEach(received::add);
                        streamEnded.countDown();
                    });
            await().atMost(Duration.ofSeconds(10)).until(() -> received.contains(": connected"));
            assertThat(streamEnded.getCount()).as("el stream sigue abierto antes del cierre").isEqualTo(1);

            long start = System.nanoTime();
            context.close();
            var closing = Duration.ofNanos(System.nanoTime() - start);

            assertThat(closing)
                    .as("el cierre no debe esperar el timeout de %d ms por el stream abierto", SHUTDOWN_PHASE_TIMEOUT_MS)
                    .isLessThan(Duration.ofSeconds(5));
            assertThat(streamEnded.await(5, TimeUnit.SECONDS))
                    .as("el cliente ve terminar el stream y puede reconectar").isTrue();
        } finally {
            closeQuietly(context);
        }
    }

    @Test
    void sinStreamsAbiertosElCierreEsInmediato() {
        var context = new AnnotationConfigServletWebServerApplicationContext(Config.class);

        long start = System.nanoTime();
        context.close();

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(5));
    }

    private static void closeQuietly(ConfigurableApplicationContext context) {
        if (context.isActive()) context.close();
    }
}
