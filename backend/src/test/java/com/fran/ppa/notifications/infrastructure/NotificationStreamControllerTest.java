package com.fran.ppa.notifications.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.io.IOException;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class NotificationStreamControllerTest {

    @Test
    void broadcastEnviaAlOwnerYNoAOtros() throws IOException {
        var controller = new NotificationStreamController();
        var aliceSpy = mock(SseEmitter.class);
        var bobSpy = mock(SseEmitter.class);
        controller.emittersByUser.computeIfAbsent("alice", k -> new CopyOnWriteArrayList<>()).add(aliceSpy);
        controller.emittersByUser.computeIfAbsent("bob", k -> new CopyOnWriteArrayList<>()).add(bobSpy);

        controller.broadcast("alert-triggered", "precio alto", "alice");

        verify(aliceSpy).send(any(SseEmitter.SseEventBuilder.class));
        verify(bobSpy, never()).send(any(SseEmitter.SseEventBuilder.class));
    }

    @Test
    void broadcastEliminaEmitterRotoDelOwner() throws IOException {
        var controller = new NotificationStreamController();
        var brokenEmitter = mock(SseEmitter.class);
        doThrow(new IOException("connection reset"))
                .when(brokenEmitter).send(any(SseEmitter.SseEventBuilder.class));
        controller.emittersByUser.computeIfAbsent("alice", k -> new CopyOnWriteArrayList<>()).add(brokenEmitter);

        controller.broadcast("alert-triggered", "precio alto", "alice");

        assertThat(controller.emittersByUser.getOrDefault("alice", new CopyOnWriteArrayList<>()))
                .doesNotContain(brokenEmitter);
    }
}
