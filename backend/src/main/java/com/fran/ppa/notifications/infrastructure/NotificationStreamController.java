package com.fran.ppa.notifications.infrastructure;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Canal SSE: el panel Angular se suscribe y recibe alertas de precio por owner. */
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationStreamController {

    static final long SSE_TIMEOUT_MS = 5 * 60_000L;

    final ConcurrentHashMap<String, CopyOnWriteArrayList<SseEmitter>> emittersByUser =
            new ConcurrentHashMap<>();

    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(Authentication auth) {
        var emitter = new SseEmitter(SSE_TIMEOUT_MS);
        var username = auth.getName();
        emittersByUser.computeIfAbsent(username, k -> new CopyOnWriteArrayList<>()).add(emitter);
        Runnable remove = () -> removeEmitter(username, emitter);
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        return emitter;
    }

    public void broadcast(String eventName, Object payload, String owner) {
        var list = emittersByUser.get(owner);
        if (list == null) return;
        for (SseEmitter emitter : list) {
            try {
                emitter.send(SseEmitter.event().name(eventName).data(payload));
            } catch (IOException e) {
                removeEmitter(owner, emitter);
            }
        }
    }

    private void removeEmitter(String username, SseEmitter emitter) {
        var list = emittersByUser.get(username);
        if (list != null) {
            list.remove(emitter);
        }
    }
}
