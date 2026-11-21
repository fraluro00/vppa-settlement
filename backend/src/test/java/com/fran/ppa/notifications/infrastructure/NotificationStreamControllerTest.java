package com.fran.ppa.notifications.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.io.IOException;
import java.util.Set;
import org.junit.jupiter.api.Test;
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
}
