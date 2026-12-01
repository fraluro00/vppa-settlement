package com.fran.ppa.notifications.infrastructure;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Latido del stream SSE: cada {@code app.sse.heartbeat-interval} (20 s por defecto) manda un comentario
 * {@code : ping} a todos los suscriptores para que proxies como Render no corten por inactividad un
 * stream sin eventos. Corre en su propio planificador (ver {@link SseHeartbeatConfig}).
 */
@Component
class SseHeartbeat {

    private final NotificationStreamController stream;

    SseHeartbeat(NotificationStreamController stream) {
        this.stream = stream;
    }

    @Scheduled(fixedDelayString = "${app.sse.heartbeat-interval:PT20S}",
            scheduler = SseHeartbeatConfig.HEARTBEAT_SCHEDULER)
    void beat() {
        stream.heartbeat();
    }
}
