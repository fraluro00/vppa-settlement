package com.fran.ppa.notifications.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;

import java.io.IOException;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class NotificationStreamControllerTest {

    @Test
    void broadcastEnviaAlOwnerYNoAOtros() throws IOException {
        var controller = new NotificationStreamController();
        var aliceSpy = mock(SseEmitter.class);
        var bobSpy = mock(SseEmitter.class);
        controller.register("alice", Set.of("ROLE_VIEWER"), aliceSpy);
        controller.register("bob", Set.of("ROLE_VIEWER"), bobSpy);

        controller.broadcast("alert.triggered", "precio alto", "alice");

        verify(aliceSpy).send(any(SseEmitter.SseEventBuilder.class));
        verify(bobSpy, never()).send(any(SseEmitter.SseEventBuilder.class));
    }

    @Test
    void broadcastEliminaEmitterRotoDelOwner() throws IOException {
        var controller = new NotificationStreamController();
        var brokenEmitter = mock(SseEmitter.class);
        doThrow(new IOException("connection reset"))
                .when(brokenEmitter).send(any(SseEmitter.SseEventBuilder.class));
        controller.register("alice", Set.of("ROLE_VIEWER"), brokenEmitter);

        controller.broadcast("alert.triggered", "precio alto", "alice");

        assertThat(controller.subscribers).noneMatch(s -> s.emitter() == brokenEmitter);
    }

    @Test
    void broadcastToRoleSoloLlegaALosEmittersConElRol() throws IOException {
        var controller = new NotificationStreamController();
        var adminEmitter = mock(SseEmitter.class);
        var viewerEmitter = mock(SseEmitter.class);
        controller.register("admin", Set.of("ROLE_ADMIN"), adminEmitter);
        controller.register("viewer", Set.of("ROLE_VIEWER"), viewerEmitter);

        controller.broadcastToRole("settlement", "liquidacion", "ROLE_ADMIN");

        verify(adminEmitter).send(any(SseEmitter.SseEventBuilder.class));
        verify(viewerEmitter, never()).send(any(SseEmitter.SseEventBuilder.class));
    }

    @Test
    void broadcastToOwnerSiguePasandoElFiltroExistente() throws IOException {
        var controller = new NotificationStreamController();
        var viewerEmitter = mock(SseEmitter.class);
        var adminEmitter = mock(SseEmitter.class);
        controller.register("viewer", Set.of("ROLE_VIEWER"), viewerEmitter);
        controller.register("admin", Set.of("ROLE_ADMIN"), adminEmitter);

        controller.broadcast("alert.triggered", "precio alto", "viewer");

        verify(viewerEmitter).send(any(SseEmitter.SseEventBuilder.class));
        verify(adminEmitter, never()).send(any(SseEmitter.SseEventBuilder.class));
    }

    // ── Latido ────────────────────────────────────────────────────────────────

    @Test
    void latidoEnviaUnComentarioPingALosSuscriptores() throws IOException {
        var controller = new NotificationStreamController();
        var alice = mock(SseEmitter.class);
        var admin = mock(SseEmitter.class);
        controller.register("alice", Set.of("ROLE_VIEWER"), alice);
        controller.register("admin", Set.of("ROLE_ADMIN"), admin);

        controller.heartbeat();

        for (var emitter : new SseEmitter[] {alice, admin}) {
            var sent = ArgumentCaptor.forClass(SseEmitter.SseEventBuilder.class);
            verify(emitter, times(1)).send(sent.capture());
            assertThat(wire(sent.getValue())).isEqualTo(": ping\n\n");
        }
    }

    @Test
    void latidoEliminaElEmitterRoto() throws IOException {
        var controller = new NotificationStreamController();
        var broken = mock(SseEmitter.class);
        var healthy = mock(SseEmitter.class);
        doThrow(new IOException("connection reset")).when(broken).send(any(SseEmitter.SseEventBuilder.class));
        controller.register("alice", Set.of("ROLE_VIEWER"), broken);
        controller.register("bob", Set.of("ROLE_VIEWER"), healthy);

        controller.heartbeat();

        assertThat(controller.subscribers).extracting(NotificationStreamController.Subscriber::emitter)
                .containsExactly(healthy);
    }

    @Test
    void latidoEliminaElEmitterYaCompletado() throws IOException {
        var controller = new NotificationStreamController();
        var completed = mock(SseEmitter.class);
        doThrow(new IllegalStateException("ResponseBodyEmitter has already completed"))
                .when(completed).send(any(SseEmitter.SseEventBuilder.class));
        controller.register("alice", Set.of("ROLE_VIEWER"), completed);

        controller.heartbeat();

        assertThat(controller.subscribers).isEmpty();
    }

    @Test
    void latidoSinSuscriptoresNoHaceNada() {
        new NotificationStreamController().heartbeat();
    }

    // ── Apagado ───────────────────────────────────────────────────────────────

    @Test
    void alCerrarElContextoSeCompletanTodosLosEmittersYSeVaciaElRegistro() {
        var controller = new NotificationStreamController();
        var alice = mock(SseEmitter.class);
        var admin = mock(SseEmitter.class);
        controller.register("alice", Set.of("ROLE_VIEWER"), alice);
        controller.register("admin", Set.of("ROLE_ADMIN"), admin);

        controller.onContextClosed();

        verify(alice).complete();
        verify(admin).complete();
        assertThat(controller.subscribers).isEmpty();
    }

    @Test
    void unEmitterQueFallaAlCompletarseNoImpideCompletarAlResto() {
        var controller = new NotificationStreamController();
        var roto = mock(SseEmitter.class);
        var sano = mock(SseEmitter.class);
        doThrow(new IllegalStateException("ya completado")).when(roto).complete();
        controller.register("alice", Set.of("ROLE_VIEWER"), roto);
        controller.register("bob", Set.of("ROLE_VIEWER"), sano);

        controller.onContextClosed();

        verify(sano).complete();
        assertThat(controller.subscribers).isEmpty();
    }

    @Test
    void conElContextoCerradoYaNoSeEnvianLatidosNiAvisos() throws IOException {
        var controller = new NotificationStreamController();
        var emitter = mock(SseEmitter.class);
        controller.register("alice", Set.of("ROLE_VIEWER"), emitter);
        controller.onContextClosed();

        controller.heartbeat();
        controller.broadcast("alert.triggered", "precio alto", "alice");

        verify(emitter, never()).send(any(SseEmitter.SseEventBuilder.class));
    }

    @Test
    void unaSuscripcionPosteriorAlCierreSeRechazaConUn503YUnaAnteriorSeQuedaAbierta() throws Exception {
        var controller = new NotificationStreamController();
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).build();
        var viewer = new TestingAuthenticationToken("viewer", "n/a", "ROLE_VIEWER");

        // Antes del cierre el stream queda abierto: nunca llega un resultado asíncrono.
        var abierto = mvc.perform(get("/api/v1/notifications/stream").principal(viewer)
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted())
                .andReturn();
        assertThatThrownBy(() -> abierto.getAsyncResult(300)).isInstanceOf(IllegalStateException.class);

        controller.onContextClosed();

        // Después, quien reconecta con el apagado en curso recibe un 503 y no queda registrado.
        mvc.perform(get("/api/v1/notifications/stream").principal(viewer).accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isServiceUnavailable());
        assertThat(controller.subscribers).isEmpty();
    }

    /** Lo que realmente viaja por el cable para un evento: la concatenación de sus fragmentos. */
    private static String wire(SseEmitter.SseEventBuilder builder) {
        return builder.build().stream()
                .map(part -> String.valueOf(part.getData()))
                .collect(Collectors.joining());
    }

    // ── Tope de streams por usuario ───────────────────────────────────────────────────────────────

    private static long streamsDe(NotificationStreamController controller, String usuario) {
        return controller.subscribers.stream().filter(s -> s.username().equals(usuario)).count();
    }

    @Test
    void alAbrirElCuartoStreamSeCierraElMasAntiguo() {
        var controller = new NotificationStreamController();
        var emitters = new java.util.ArrayList<SseEmitter>();
        for (int i = 0; i < 4; i++) {
            var emitter = mock(SseEmitter.class);
            emitters.add(emitter);
            controller.register("alice", Set.of("ROLE_VIEWER"), emitter);
        }

        verify(emitters.get(0)).complete();
        verify(emitters.get(1), never()).complete();
        verify(emitters.get(2), never()).complete();
        verify(emitters.get(3), never()).complete();
        assertThat(streamsDe(controller, "alice")).isEqualTo(3);
        assertThat(controller.subscribers).noneMatch(s -> s.emitter() == emitters.get(0));
    }

    @Test
    void elStreamExpulsadoRecibeElEventoReplacedAntesDeCerrarse() throws IOException {
        var controller = new NotificationStreamController();
        var emitters = new java.util.ArrayList<SseEmitter>();
        for (int i = 0; i < 4; i++) {
            var emitter = mock(SseEmitter.class);
            emitters.add(emitter);
            controller.register("alice", Set.of("ROLE_VIEWER"), emitter);
        }

        var primero = emitters.get(0);
        var orden = org.mockito.Mockito.inOrder(primero);
        var evento = ArgumentCaptor.forClass(SseEmitter.SseEventBuilder.class);
        orden.verify(primero).send(evento.capture());
        orden.verify(primero).complete();
        var texto = evento.getValue().build().stream()
                .map(d -> String.valueOf(d.getData())).collect(Collectors.joining());
        assertThat(texto).contains("event:" + NotificationStreamController.REPLACED_EVENT);
    }

    @Test
    void losStreamsQueSeQuedanNoRecibenElEventoReplaced() throws IOException {
        var controller = new NotificationStreamController();
        var emitters = new java.util.ArrayList<SseEmitter>();
        for (int i = 0; i < 4; i++) {
            var emitter = mock(SseEmitter.class);
            emitters.add(emitter);
            controller.register("alice", Set.of("ROLE_VIEWER"), emitter);
        }

        for (int i = 1; i < 4; i++) verify(emitters.get(i), never()).send(any(SseEmitter.SseEventBuilder.class));
    }

    @Test
    void siNoSePuedeAvisarAlExpulsadoSeCierraIgualYSeAbreElNuevo() throws IOException {
        var controller = new NotificationStreamController();
        var roto = mock(SseEmitter.class);
        doThrow(new IOException("connection reset")).when(roto).send(any(SseEmitter.SseEventBuilder.class));
        controller.register("alice", Set.of("ROLE_VIEWER"), roto);
        for (int i = 0; i < 3; i++) controller.register("alice", Set.of("ROLE_VIEWER"), mock(SseEmitter.class));

        verify(roto).complete();
        assertThat(streamsDe(controller, "alice")).isEqualTo(3);
    }

    @Test
    void hastaTresStreamsPorUsuarioNoSeCierraNinguno() {
        var controller = new NotificationStreamController();
        var emitters = new java.util.ArrayList<SseEmitter>();
        for (int i = 0; i < 3; i++) {
            var emitter = mock(SseEmitter.class);
            emitters.add(emitter);
            controller.register("alice", Set.of("ROLE_VIEWER"), emitter);
        }

        emitters.forEach(e -> verify(e, never()).complete());
        assertThat(streamsDe(controller, "alice")).isEqualTo(3);
    }

    @Test
    void elTopeEsPorUsuarioYNoAfectaALosStreamsDeOtros() {
        var controller = new NotificationStreamController();
        var bob = mock(SseEmitter.class);
        controller.register("bob", Set.of("ROLE_VIEWER"), bob);
        for (int i = 0; i < 10; i++) controller.register("alice", Set.of("ROLE_VIEWER"), mock(SseEmitter.class));

        verify(bob, never()).complete();
        assertThat(streamsDe(controller, "bob")).isEqualTo(1);
        assertThat(streamsDe(controller, "alice")).isEqualTo(3);
    }

    @Test
    void elStreamExpulsadoNoRecibeMasAvisosPeroLosVigentesSi() throws IOException {
        var controller = new NotificationStreamController();
        var emitters = new java.util.ArrayList<SseEmitter>();
        for (int i = 0; i < 4; i++) {
            var emitter = mock(SseEmitter.class);
            emitters.add(emitter);
            controller.register("alice", Set.of("ROLE_VIEWER"), emitter);
        }

        controller.broadcast("alert.triggered", "precio alto", "alice");

        // El expulsado solo recibió el «replaced» de su expulsión (uno), no el aviso; los vigentes, solo el aviso.
        verify(emitters.get(0), times(1)).send(any(SseEmitter.SseEventBuilder.class));
        for (int i = 1; i < 4; i++) verify(emitters.get(i), times(1)).send(any(SseEmitter.SseEventBuilder.class));
    }

    @Test
    void unEmitterQueFallaAlCerrarseNoImpideAbrirElNuevo() {
        var controller = new NotificationStreamController();
        var roto = mock(SseEmitter.class);
        doThrow(new IllegalStateException("ya completado")).when(roto).complete();
        controller.register("alice", Set.of("ROLE_VIEWER"), roto);
        for (int i = 0; i < 3; i++) controller.register("alice", Set.of("ROLE_VIEWER"), mock(SseEmitter.class));

        assertThat(streamsDe(controller, "alice")).isEqualTo(3);
    }

    @Test
    void conAltasSimultaneasDelMismoUsuarioNuncaSePasaDelTope() throws Exception {
        var controller = new NotificationStreamController();
        var pool = java.util.concurrent.Executors.newFixedThreadPool(16);
        try {
            var salida = new java.util.concurrent.CountDownLatch(1);
            var tareas = new java.util.ArrayList<java.util.concurrent.Future<?>>();
            for (int i = 0; i < 100; i++) {
                tareas.add(pool.submit(() -> {
                    salida.await();
                    controller.register("alice", Set.of("ROLE_VIEWER"), mock(SseEmitter.class));
                    return null;
                }));
            }
            salida.countDown();
            for (var t : tareas) t.get();
        } finally {
            pool.shutdownNow();
        }

        assertThat(streamsDe(controller, "alice")).isEqualTo(3);
    }

    @Test
    void elEndpointRespetaElTopeAlAbrirStreamsReales() {
        var controller = new NotificationStreamController();
        var auth = new TestingAuthenticationToken("alice", "x", "ROLE_VIEWER");

        for (int i = 0; i < 5; i++) controller.stream(auth);

        assertThat(streamsDe(controller, "alice")).isEqualTo(3);
    }

    // ── Un suscriptor que falla no corta el reparto ───────────────────────────────────────────────

    @Test
    void unEmitterCompletadoDuranteElBroadcastPorRolNoCortaElRestoNiLanza() throws IOException {
        var controller = new NotificationStreamController();
        var antes = mock(SseEmitter.class);
        var completado = mock(SseEmitter.class);
        var despues = mock(SseEmitter.class);
        doThrow(new IllegalStateException("ResponseBodyEmitter has already completed"))
                .when(completado).send(any(SseEmitter.SseEventBuilder.class));
        controller.register("a", Set.of("ROLE_ADMIN"), antes);
        controller.register("b", Set.of("ROLE_ADMIN"), completado);
        controller.register("c", Set.of("ROLE_ADMIN"), despues);

        assertThatCode(() -> controller.broadcastToRole("settlement", "liquidacion", "ROLE_ADMIN"))
                .doesNotThrowAnyException();

        verify(antes).send(any(SseEmitter.SseEventBuilder.class));
        verify(despues).send(any(SseEmitter.SseEventBuilder.class)); // el que va detrás del fallo también lo recibe
        assertThat(controller.subscribers).noneMatch(s -> s.emitter() == completado);
    }

    @Test
    void unEmitterCompletadoDuranteElBroadcastAlPropietarioNoCortaElRestoNiLanza() throws IOException {
        var controller = new NotificationStreamController();
        var completado = mock(SseEmitter.class);
        var vigente = mock(SseEmitter.class);
        doThrow(new IllegalStateException("completado")).when(completado).send(any(SseEmitter.SseEventBuilder.class));
        controller.register("alice", Set.of("ROLE_VIEWER"), completado);
        controller.register("alice", Set.of("ROLE_VIEWER"), vigente);

        assertThatCode(() -> controller.broadcast("alert.triggered", "precio alto", "alice"))
                .doesNotThrowAnyException();

        verify(vigente).send(any(SseEmitter.SseEventBuilder.class));
        assertThat(controller.subscribers).noneMatch(s -> s.emitter() == completado);
    }

    @Test
    void unEmitterRealCompletadoSeRetiraSinLanzar() {
        var controller = new NotificationStreamController();
        var real = new SseEmitter(60_000L);
        real.complete(); // send sobre un emitter completado lanza IllegalStateException
        controller.register("alice", Set.of("ROLE_VIEWER"), real);

        assertThatCode(() -> controller.broadcast("alert.triggered", "x", "alice")).doesNotThrowAnyException();

        assertThat(controller.subscribers).isEmpty();
    }

    @Test
    void unaExpulsionConcurrenteConUnBroadcastNoHaceFallarElReparto() throws Exception {
        var controller = new NotificationStreamController();
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var salida = new java.util.concurrent.CountDownLatch(1);
            var errores = new java.util.concurrent.CopyOnWriteArrayList<Throwable>();
            var tareas = new java.util.ArrayList<java.util.concurrent.Future<?>>();
            tareas.add(pool.submit(() -> {
                salida.await();
                for (int i = 0; i < 300; i++) controller.register("alice", Set.of("ROLE_ADMIN"), new SseEmitter(60_000L));
                return null;
            }));
            tareas.add(pool.submit(() -> {
                salida.await();
                for (int i = 0; i < 300; i++) {
                    try {
                        controller.broadcastToRole("settlement", "liquidacion", "ROLE_ADMIN");
                    } catch (Throwable t) {
                        errores.add(t);
                    }
                }
                return null;
            }));
            salida.countDown();
            for (var t : tareas) t.get();

            assertThat(errores).isEmpty();
        } finally {
            pool.shutdownNow();
        }
    }
}
