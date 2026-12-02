package com.fran.ppa.shared.security;

import com.fran.ppa.shared.error.TooManyRequestsException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Freno a la fuerza bruta sobre el login. Solo cuenta los intentos fallidos, en una ventana deslizante:
 * por IP (frena a quien prueba muchas combinaciones) y por usuario (frena un ataque repartido entre muchas
 * IP contra una misma cuenta). Un login correcto reinicia los contadores de esa IP y de ese usuario.
 * Para que nadie pueda dejar fuera a un usuario legítimo gastándole los intentos desde otras IP, el par
 * (IP, usuario) que haya entrado bien en las últimas 24 h queda exento del bloqueo por usuario; el de la IP
 * sigue aplicando.
 * Estado en memoria: con una sola instancia (la demo) basta; con varias habría que compartirlo.
 */
@Component
public class LoginRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(LoginRateLimiter.class);

    /** Tope de claves en memoria por defecto: un atacante que inventa usuarios no puede hacerla crecer sin límite. */
    static final int DEFAULT_MAX_TRACKED_KEYS = 10_000;

    private final Clock clock;
    private final Duration window;
    private final int maxFailuresPerIp;
    private final int maxFailuresPerUsername;
    private final Duration knownPairTtl;
    private final int maxTrackedKeys;

    private final Map<String, Deque<Instant>> failuresByIp = new HashMap<>();
    private final Map<String, Deque<Instant>> failuresByUsername = new HashMap<>();
    /** Hasta cuándo dura el bloqueo ya registrado en el log de cada IP o usuario, para registrarlo una sola vez. */
    private final Map<String, Instant> blockLoggedUntil = new HashMap<>();
    /** Ya se avisó de que ese registro está lleno (un solo aviso hasta que vuelva a haber sitio). */
    private boolean blockLogFullWarned;
    /** Último login correcto de cada par «ip|usuario». */
    private final Map<String, Instant> lastSuccessByPair = new HashMap<>();

    public LoginRateLimiter(
            Clock clock,
            @Value("${app.security.login-rate-limit.window:PT1M}") Duration window,
            @Value("${app.security.login-rate-limit.max-failures-per-ip:5}") int maxFailuresPerIp,
            @Value("${app.security.login-rate-limit.max-failures-per-username:10}") int maxFailuresPerUsername,
            @Value("${app.security.login-rate-limit.known-pair-ttl:PT24H}") Duration knownPairTtl,
            @Value("${app.security.login-rate-limit.max-tracked-keys:10000}") int maxTrackedKeys) {
        this.clock = clock;
        this.window = window;
        this.maxFailuresPerIp = maxFailuresPerIp;
        this.maxFailuresPerUsername = maxFailuresPerUsername;
        this.knownPairTtl = knownPairTtl;
        this.maxTrackedKeys = maxTrackedKeys;
    }

    /** Lanza {@link TooManyRequestsException} si la IP o el usuario han agotado sus intentos fallidos. */
    private void checkAllowed(String ip, String username) {
        var now = clock.instant();
        var byIp = retryAfter(failuresByIp.get(ip), maxFailuresPerIp, now);
        var byUser = isKnownPair(ip, username, now)
                ? Duration.ZERO
                : retryAfter(failuresByUsername.get(normalize(username)), maxFailuresPerUsername, now);
        var wait = byIp.compareTo(byUser) >= 0 ? byIp : byUser;
        if (!wait.isZero()) {
            // Solo la transición a bloqueado: durante un ataque, un aviso por petición inflaría el log. El nombre
            // de usuario no se escribe (lo controla quien ataca).
            if (!byIp.isZero()) logBlockOnce("ip|" + ip, now, byIp, "la IP " + ip);
            if (!byUser.isZero()) logBlockOnce("user|" + normalize(username), now, byUser, "un usuario (último intento desde " + ip + ")");
            throw new TooManyRequestsException(wait);
        }
    }

    private void logBlockOnce(String key, Instant now, Duration wait, String who) {
        var until = blockLoggedUntil.get(key);
        if (until != null && until.isAfter(now)) return;
        if (blockLoggedUntil.size() >= maxTrackedKeys) blockLoggedUntil.values().removeIf(t -> !t.isAfter(now));
        if (blockLoggedUntil.size() >= maxTrackedKeys) {
            // Sin sitio no se sabe si este bloqueo ya se registró: no se escribe nada, o el log crecería con cada
            // petición justo durante un ataque grande. Un único aviso dice que se ha dejado de registrar.
            if (!blockLogFullWarned) {
                blockLogFullWarned = true;
                log.warn("El registro de bloqueos del login está lleno ({} entradas): no se registrarán más "
                        + "hasta que caduquen los actuales", maxTrackedKeys);
            }
            return;
        }
        blockLogFullWarned = false;
        blockLoggedUntil.put(key, now.plus(wait));
        log.warn("Login bloqueado por exceso de intentos fallidos para {} durante {} s", who, wait.toSeconds());
    }

    /**
     * Comprueba el límite y cuenta el intento en un solo paso atómico, como si fuera un fallo: si el login
     * sale bien, {@link #recordSuccess} lo deshace. Hacerlo en dos pasos (comprobar, autenticar con bcrypt,
     * contar) dejaba pasar a todas las peticiones en vuelo a la vez: una ráfaga en paralelo saltaba el límite.
     */
    public synchronized void acquire(String ip, String username) {
        checkAllowed(ip, username);
        recordFailure(ip, username);
    }

    private void recordFailure(String ip, String username) {
        var now = clock.instant();
        record(failuresByIp, ip, now);
        record(failuresByUsername, normalize(username), now);
    }

    /** El usuario legítimo ha entrado: empieza de cero para esta IP y este usuario. */
    public synchronized void recordSuccess(String ip, String username) {
        failuresByIp.remove(ip);
        failuresByUsername.remove(normalize(username));
        rememberPair(ip, username, clock.instant());
    }

    /** Solo para tests: olvida todos los intentos. */
    synchronized void reset() {
        failuresByIp.clear();
        failuresByUsername.clear();
        lastSuccessByPair.clear();
        blockLoggedUntil.clear();
        blockLogFullWarned = false;
    }

    /** Solo para tests: cuántos pares (IP, usuario) conocidos hay en memoria. */
    synchronized int knownPairCount() {
        return lastSuccessByPair.size();
    }

    /** Solo para tests: cuántas IP con fallos recientes hay en memoria. */
    synchronized int trackedIpCount() {
        return failuresByIp.size();
    }

    /** Solo para tests: cuántos usuarios con fallos recientes hay en memoria. */
    synchronized int trackedUsernameCount() {
        return failuresByUsername.size();
    }

    private static String pairKey(String ip, String username) {
        return ip + '|' + normalize(username);
    }

    private boolean isKnownPair(String ip, String username, Instant now) {
        var key = pairKey(ip, username);
        var lastSuccess = lastSuccessByPair.get(key);
        if (lastSuccess == null) return false;
        if (lastSuccess.plus(knownPairTtl).isAfter(now)) return true;
        lastSuccessByPair.remove(key);
        return false;
    }

    private void rememberPair(String ip, String username, Instant now) {
        var key = pairKey(ip, username);
        if (!lastSuccessByPair.containsKey(key) && lastSuccessByPair.size() >= maxTrackedKeys) {
            lastSuccessByPair.values().removeIf(t -> !t.plus(knownPairTtl).isAfter(now));
            // Sigue lleno: el par nuevo no se recuerda y su usuario queda sujeto al límite por usuario.
            if (lastSuccessByPair.size() >= maxTrackedKeys) return;
        }
        lastSuccessByPair.put(key, now);
    }

    private Duration retryAfter(Deque<Instant> failures, int max, Instant now) {
        if (failures == null) return Duration.ZERO;
        dropExpired(failures, now);
        if (failures.size() < max) return Duration.ZERO;
        // Se libera un hueco cuando caduca el fallo más antiguo de la ventana.
        return Duration.between(now, failures.peekFirst().plus(window));
    }

    private void record(Map<String, Deque<Instant>> byKey, String key, Instant now) {
        var failures = byKey.get(key);
        if (failures == null) {
            if (byKey.size() >= maxTrackedKeys) purgeExpired(byKey, now);
            // Sigue lleno: la clave nueva no se registra (el contador de la otra dimensión sigue frenando).
            if (byKey.size() >= maxTrackedKeys) return;
            failures = new ArrayDeque<>();
            byKey.put(key, failures);
        }
        dropExpired(failures, now);
        failures.addLast(now);
    }

    private void dropExpired(Deque<Instant> failures, Instant now) {
        var limit = now.minus(window);
        while (!failures.isEmpty() && !failures.peekFirst().isAfter(limit)) failures.removeFirst();
    }

    private void purgeExpired(Map<String, Deque<Instant>> byKey, Instant now) {
        byKey.values().removeIf(failures -> {
            dropExpired(failures, now);
            return failures.isEmpty();
        });
    }

    /** El usuario se compara sin distinguir mayúsculas ni espacios en los bordes: «Admin» no evita el límite de «admin». */
    private static String normalize(String username) {
        return username.strip().toLowerCase(Locale.ROOT);
    }
}
