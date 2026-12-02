package com.fran.ppa.notifications.infrastructure;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Canal SSE: el panel Angular se suscribe y recibe eventos de precio y liquidación. */
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationStreamController {

    static final long SSE_TIMEOUT_MS = 5 * 60_000L;

    /** Streams abiertos a la vez por usuario: al abrir otro se cierra el más antiguo (varias pestañas sí, miles no). */
    static final int MAX_STREAMS_PER_USER = 3;

    /**
     * Evento que se manda al stream expulsado justo antes de cerrarlo. El cliente que lo recibe no debe
     * reconectar solo: si lo hiciera, con más de 3 pestañas se turnarían indefinidamente.
     */
    static final String REPLACED_EVENT = "replaced";

    record Subscriber(String username, Set<String> authorities, SseEmitter emitter) {}

    final CopyOnWriteArrayList<Subscriber> subscribers = new CopyOnWriteArrayList<>();

    /**
     * Serializa solo las altas: el alta y la expulsión por el tope de un usuario deben ser un único paso. Sin él,
     * dos altas simultáneas verían el mismo stream como el más antiguo y lo expulsarían (y le avisarían con
     * {@code replaced}) las dos. El recuento final saldría igual, porque cada alta expulsa lo que sobra de lo que
     * ve; por eso el test cuenta los avisos por stream y no solo cuántos quedan. Las bajas y los envíos no lo
     * necesitan (la lista es concurrente).
     */
    private final Object registerLock = new Object();

    /** Se activa al empezar el apagado: las suscripciones nuevas se rechazan con 503. */
    private volatile boolean shuttingDown;

    /**
     * Donde se avisa y se cierra a los streams expulsados. Escribir en el socket de un cliente lento o medio
     * muerto puede bloquear, y no debe retrasar la apertura del stream nuevo: en producción es el pool del
     * latido, que ya existe para eso.
     */
    private final Executor closer;

    public NotificationStreamController(@Qualifier(SseHeartbeatConfig.HEARTBEAT_SCHEDULER) Executor closer) {
        this.closer = closer;
    }

    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(Authentication auth) {
        // Un cliente que reconecta nada más cerrarle el stream puede llegar antes de que Tomcat deje de
        // aceptar conexiones: con un 503 sigue en «reconectando» y no cree haber recuperado el servicio.
        if (shuttingDown) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "El servidor se está apagando");
        }
        var emitter = new SseEmitter(SSE_TIMEOUT_MS);
        var authorities = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toUnmodifiableSet());
        register(auth.getName(), authorities, emitter);
        sendConnected(emitter);
        // Carrera mínima: el apagado empezó entre la comprobación de arriba y el registro.
        if (shuttingDown) emitter.complete();
        return emitter;
    }

    private static void closeReplaced(Subscriber old) {
        try {
            old.emitter().send(SseEmitter.event().name(REPLACED_EVENT).data("{}"));
        } catch (IOException | RuntimeException e) {
            // Si no se le puede avisar, se cierra igual: reconectará con backoff, que es lo mejor posible.
        }
        try {
            old.emitter().complete();
        } catch (RuntimeException e) {
            // Un emitter ya roto no debe impedir cerrar el resto.
        }
    }

    /**
     * Al empezar el apagado se completan todos los streams. El apagado ordenado de Spring espera a que
     * terminen las peticiones en curso (hasta 30 s) y un stream SSE no termina nunca por sí solo: sin esto,
     * parar el backend se queda esperando y los clientes tardan en enterarse. Se hace en
     * {@link ContextClosedEvent} y no en un {@code @PreDestroy}, que llegaría después de esa espera.
     * Los clientes ven el cierre y reconectan solos; mientras dura el apagado se les rechaza con 503.
     */
    @EventListener(ContextClosedEvent.class)
    public void onContextClosed() {
        shuttingDown = true;
        for (var sub : subscribers) {
            try {
                sub.emitter().complete();
            } catch (RuntimeException e) {
                // Un emitter ya roto no debe impedir cerrar el resto.
            }
        }
        subscribers.clear();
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
        var evicted = new ArrayList<Subscriber>();
        // Alta y expulsión juntas: dos altas simultáneas del mismo usuario no deben pasarse del tope.
        synchronized (registerLock) {
            subscribers.add(sub);
            var mine = subscribers.stream().filter(s -> s.username().equals(username)).toList();
            for (int i = 0; i < mine.size() - MAX_STREAMS_PER_USER; i++) {
                evicted.add(mine.get(i)); // la lista conserva el orden de alta: los primeros son los más antiguos
            }
            subscribers.removeAll(evicted);
        }
        // Ya no figuran en la lista, así que los avisos no les llegan; el aviso y el cierre van aparte.
        for (var old : evicted) {
            try {
                closer.execute(() -> closeReplaced(old));
            } catch (RejectedExecutionException e) {
                closeReplaced(old); // pool parado (apagado): mejor cerrarlo aquí que dejarlo abierto
            }
        }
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
     * Manda un comentario SSE («: ping») a todos los suscriptores. Lo invoca {@link SseHeartbeat} cada
     * ~20 s: los clientes lo ignoran, pero evita que proxies como Render cierren por inactividad un stream
     * sin eventos y permite detectar antes las conexiones muertas.
     */
    public void heartbeat() {
        for (var sub : subscribers) {
            try {
                sub.emitter().send(SseEmitter.event().comment(" ping"));
            } catch (IOException | IllegalStateException e) {
                subscribers.remove(sub);
            }
        }
    }

    /**
     * Un fallo con un suscriptor no debe cortar el reparto al resto ni subir a quien emite (el listener de
     * Kafka reintentaría y acabaría en la DLT por un fallo de notificación). Un emitter ya completado, por
     * ejemplo el que expulsa {@link #register} desde otro hilo, lanza {@link IllegalStateException}.
     */
    private void send(Subscriber sub, String eventName, Object payload) {
        try {
            sub.emitter().send(SseEmitter.event().name(eventName).data(payload));
        } catch (IOException | IllegalStateException e) {
            subscribers.remove(sub);
        }
    }
}
