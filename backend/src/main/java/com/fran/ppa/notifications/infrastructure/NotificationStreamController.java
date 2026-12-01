package com.fran.ppa.notifications.infrastructure;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Canal SSE: el panel Angular se suscribe y recibe eventos de precio y liquidación. */
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationStreamController {

    static final long SSE_TIMEOUT_MS = 5 * 60_000L;

    record Subscriber(String username, Set<String> authorities, SseEmitter emitter) {}

    final CopyOnWriteArrayList<Subscriber> subscribers = new CopyOnWriteArrayList<>();

    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(Authentication auth) {
        var emitter = new SseEmitter(SSE_TIMEOUT_MS);
        var authorities = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toUnmodifiableSet());
        register(auth.getName(), authorities, emitter);
        sendConnected(emitter);
        return emitter;
    }

    /**
     * Comentario inicial («: connected»): obliga a enviar ya las cabeceras. Sin él, Spring no responde
     * hasta la primera escritura (hasta 20 s, el primer latido) y el cliente no sabría que está conectado.
     */
    private void sendConnected(SseEmitter emitter) {
        try {
            emitter.send(SseEmitter.event().comment(" connected"));
        } catch (IOException | IllegalStateException e) {
            // Si el cliente ya se ha ido, el emitter se limpia por sus callbacks.
        }
    }

    void register(String username, Set<String> authorities, SseEmitter emitter) {
        var sub = new Subscriber(username, authorities, emitter);
        subscribers.add(sub);
        Runnable remove = () -> subscribers.remove(sub);
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(e -> remove.run());
    }

    public void broadcast(String eventName, Object payload, String owner) {
        for (var sub : subscribers) {
            if (sub.username().equals(owner)) {
                send(sub, eventName, payload);
            }
        }
    }

    public void broadcastToRole(String eventName, Object payload, String role) {
        for (var sub : subscribers) {
            if (sub.authorities().contains(role)) {
                send(sub, eventName, payload);
            }
        }
    }

    /**
     * Latido: un comentario SSE («: ping») cada ~20 s. Los clientes lo ignoran, pero evita que
     * proxies como Render cierren por inactividad un stream sin eventos y permite detectar antes
     * las conexiones muertas.
     */
    @Scheduled(fixedDelayString = "${app.sse.heartbeat-interval:PT20S}")
    public void heartbeat() {
        for (var sub : subscribers) {
            try {
                sub.emitter().send(SseEmitter.event().comment(" ping"));
            } catch (IOException | IllegalStateException e) {
                subscribers.remove(sub);
            }
        }
    }

    private void send(Subscriber sub, String eventName, Object payload) {
        try {
            sub.emitter().send(SseEmitter.event().name(eventName).data(payload));
        } catch (IOException e) {
            subscribers.remove(sub);
        }
    }
}
