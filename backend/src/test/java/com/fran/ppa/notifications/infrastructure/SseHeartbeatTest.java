package com.fran.ppa.notifications.infrastructure;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;

class SseHeartbeatTest {

    @Test
    void cadaLatidoSeLoPasaAlStream() {
        var stream = mock(NotificationStreamController.class);

        new SseHeartbeat(stream).beat();

        verify(stream).heartbeat();
    }
}
