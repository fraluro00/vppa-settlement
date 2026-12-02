package com.fran.ppa.shared.error;

import java.time.Duration;

/** Se han superado los intentos permitidos; se puede reintentar pasado {@code retryAfterSeconds}. */
public class TooManyRequestsException extends RuntimeException {

    private final long retryAfterSeconds;

    public TooManyRequestsException(Duration retryAfter) {
        // Se redondea hacia arriba: reintentar un instante antes de tiempo volvería a recibir un 429.
        this(Math.max(1, (retryAfter.toMillis() + 999) / 1000));
    }

    private TooManyRequestsException(long retryAfterSeconds) {
        super("Demasiados intentos fallidos. Inténtalo de nuevo en " + retryAfterSeconds + " s.");
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
