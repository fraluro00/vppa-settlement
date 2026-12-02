package com.fran.ppa.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fran.ppa.shared.error.TooManyRequestsException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class LoginRateLimiterTest {

    /** Reloj manual: los tests avanzan el tiempo sin esperar. */
    static class ManualClock extends Clock {
        private Instant now = Instant.parse("2026-12-01T10:00:00Z");

        void advance(Duration d) { now = now.plus(d); }

        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private final Logger rateLimiterLog = (Logger) LoggerFactory.getLogger(LoginRateLimiter.class);

    @BeforeEach
    void capturarLogs() {
        logs.start();
        rateLimiterLog.addAppender(logs);
    }

    @AfterEach
    void soltarLogs() {
        rateLimiterLog.detachAppender(logs);
    }

    private long avisosDeBloqueo() {
        return logs.list.stream().filter(e -> e.getLevel() == Level.WARN).count();
    }

    private final ManualClock clock = new ManualClock();
    private final LoginRateLimiter limiter = new LoginRateLimiter(clock, Duration.ofMinutes(1), 5, 10, Duration.ofHours(24));

    private void fallar(String ip, String usuario, int veces) {
        for (int i = 0; i < veces; i++) {
            limiter.acquire(ip, usuario);
        }
    }

    @Test
    void cincoFallosDesdeUnaIpSonPermitidosYElSextoIntentoSeBloquea() {
        fallar("1.1.1.1", "admin", 5);

        assertThatThrownBy(() -> limiter.checkAllowed("1.1.1.1", "admin"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void elBloqueoDeUnaIpNoAfectaAOtraIpNiAOtroUsuario() {
        fallar("1.1.1.1", "admin", 5);

        assertThatCode(() -> limiter.checkAllowed("2.2.2.2", "viewer")).doesNotThrowAnyException();
    }

    @Test
    void diezFallosContraUnUsuarioDesdeIpDistintasBloqueanEseUsuario() {
        for (int i = 0; i < 10; i++) fallar("10.0.0." + i, "admin", 1);

        assertThatThrownBy(() -> limiter.checkAllowed("10.0.0.99", "admin"))
                .isInstanceOf(TooManyRequestsException.class);
        assertThatCode(() -> limiter.checkAllowed("10.0.0.99", "viewer")).doesNotThrowAnyException();
    }

    @Test
    void nueveFallosContraUnUsuarioDesdeIpDistintasNoLoBloquean() {
        for (int i = 0; i < 9; i++) fallar("10.0.0." + i, "admin", 1);

        assertThatCode(() -> limiter.checkAllowed("10.0.0.99", "admin")).doesNotThrowAnyException();
    }

    @Test
    void elUsuarioSeNormalizaParaQueMayusculasYEspaciosNoEvitenElLimite() {
        for (int i = 0; i < 5; i++) fallar("10.0.0." + i, i % 2 == 0 ? "Admin" : " admin ", 2);

        assertThatThrownBy(() -> limiter.checkAllowed("10.0.0.99", "ADMIN"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void unLoginCorrectoReiniciaLosContadoresDeEsaIpYEseUsuario() {
        fallar("1.1.1.1", "admin", 4);
        limiter.recordSuccess("1.1.1.1", "admin");

        fallar("1.1.1.1", "admin", 4); // otros cuatro: sin el reinicio ya estaría bloqueado
        assertThatCode(() -> limiter.checkAllowed("1.1.1.1", "admin")).doesNotThrowAnyException();
    }

    @Test
    void unLoginCorrectoReiniciaElContadorDelUsuarioAunqueLosFallosVinieranDeOtrasIp() {
        for (int i = 0; i < 8; i++) fallar("10.0.0." + i, "admin", 1);
        limiter.recordSuccess("10.0.0.50", "admin");

        for (int i = 0; i < 8; i++) fallar("10.0.1." + i, "admin", 1); // sin el reinicio serían 16 ≥ 10
        assertThatCode(() -> limiter.checkAllowed("10.0.2.1", "admin")).doesNotThrowAnyException();
    }

    @Test
    void unLoginCorrectoNoReiniciaLosContadoresDeOtrosUsuariosNiOtrasIp() {
        fallar("1.1.1.1", "viewer", 5);
        limiter.recordSuccess("2.2.2.2", "admin");

        assertThatThrownBy(() -> limiter.checkAllowed("1.1.1.1", "viewer"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void pasadaLaVentanaSeVuelvePoderIntentar() {
        fallar("1.1.1.1", "admin", 5);

        clock.advance(Duration.ofSeconds(60));

        assertThatCode(() -> limiter.checkAllowed("1.1.1.1", "admin")).doesNotThrowAnyException();
    }

    @Test
    void justoAntesDeCumplirseLaVentanaSigueBloqueado() {
        fallar("1.1.1.1", "admin", 5);

        clock.advance(Duration.ofSeconds(59));

        assertThatThrownBy(() -> limiter.checkAllowed("1.1.1.1", "admin"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void laVentanaEsDeslizanteYLosFallosAntiguosDejanDeContar() {
        fallar("1.1.1.1", "admin", 3);
        clock.advance(Duration.ofSeconds(40));
        fallar("1.1.1.1", "admin", 2); // 5 en total, pero 3 de ellos caducan a los 60 s
        assertThatThrownBy(() -> limiter.checkAllowed("1.1.1.1", "admin"))
                .isInstanceOf(TooManyRequestsException.class);

        clock.advance(Duration.ofSeconds(21)); // los 3 primeros ya tienen más de 60 s

        assertThatCode(() -> limiter.checkAllowed("1.1.1.1", "admin")).doesNotThrowAnyException();
    }

    @Test
    void elTiempoDeEsperaEsLoQueFaltaParaQueCaduqueElFalloMasAntiguo() {
        fallar("1.1.1.1", "admin", 5);
        clock.advance(Duration.ofSeconds(20));

        assertThatThrownBy(() -> limiter.checkAllowed("1.1.1.1", "admin"))
                .isInstanceOfSatisfying(TooManyRequestsException.class,
                        e -> assertThat(e.getRetryAfterSeconds()).isEqualTo(40));
    }

    @Test
    void elTiempoDeEsperaSeRedondeaAlSegundoSuperiorYNuncaEsCero() {
        assertThat(new TooManyRequestsException(Duration.ofMillis(1)).getRetryAfterSeconds()).isEqualTo(1);
        assertThat(new TooManyRequestsException(Duration.ofMillis(1001)).getRetryAfterSeconds()).isEqualTo(2);
        assertThat(new TooManyRequestsException(Duration.ZERO).getRetryAfterSeconds()).isEqualTo(1);
    }

    @Test
    void siEstanBloqueadosLaIpYElUsuarioEsperaElMayorDeLosDosTiempos() {
        for (int i = 0; i < 10; i++) limiter.recordFailure("9.9.9." + i, "admin"); // usuario libre en 60 s
        clock.advance(Duration.ofSeconds(30));
        for (int i = 0; i < 5; i++) limiter.recordFailure("1.1.1.1", "otro"); // IP libre en 60 s desde ahora

        assertThatThrownBy(() -> limiter.checkAllowed("1.1.1.1", "admin"))
                .isInstanceOfSatisfying(TooManyRequestsException.class,
                        e -> assertThat(e.getRetryAfterSeconds()).isEqualTo(60));
    }

    @Test
    void unIntentoBloqueadoNoAlargaElBloqueo() {
        fallar("1.1.1.1", "admin", 5);
        clock.advance(Duration.ofSeconds(30));
        for (int i = 0; i < 20; i++) {
            assertThatThrownBy(() -> limiter.checkAllowed("1.1.1.1", "admin"))
                    .isInstanceOf(TooManyRequestsException.class);
        }

        clock.advance(Duration.ofSeconds(30));

        assertThatCode(() -> limiter.checkAllowed("1.1.1.1", "admin")).doesNotThrowAnyException();
    }

    @Test
    void laMemoriaTieneUnTopeAunqueSeInventenUsuarios() {
        for (int i = 0; i < LoginRateLimiter.MAX_TRACKED_KEYS + 500; i++) {
            limiter.recordFailure("1.1.1.1", "usuario-" + i);
        }
        // Las claves nuevas ya no se registran, pero la IP sigue frenada.
        assertThatThrownBy(() -> limiter.checkAllowed("1.1.1.1", "usuario-nuevo"))
                .isInstanceOf(TooManyRequestsException.class);

        clock.advance(Duration.ofMinutes(2)); // todo caduca: se hace sitio de nuevo
        limiter.recordFailure("3.3.3.3", "otro-usuario");
        for (int i = 0; i < 9; i++) limiter.recordFailure("4." + i + ".0.0", "otro-usuario");
        assertThatThrownBy(() -> limiter.checkAllowed("5.5.5.5", "otro-usuario"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    // ── Exención por par (IP, usuario) con un login correcto en las últimas 24 h ──────────────────

    /** Gasta los 10 intentos del usuario desde otras IP. */
    private void agotarAlUsuario(String usuario) {
        for (int i = 0; i < 10; i++) fallar("66.66.66." + i, usuario, 1);
    }

    @Test
    void elParQueHaEntradoBienNoQuedaBloqueadoPorLosFallosDeOtrasIp() {
        limiter.recordSuccess("1.1.1.1", "admin");
        agotarAlUsuario("admin");

        assertThatCode(() -> limiter.checkAllowed("1.1.1.1", "admin")).doesNotThrowAnyException();
        assertThatThrownBy(() -> limiter.checkAllowed("2.2.2.2", "admin"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void laExencionSoloVale24Horas() {
        limiter.recordSuccess("1.1.1.1", "admin");
        clock.advance(Duration.ofHours(23));
        agotarAlUsuario("admin");
        assertThatCode(() -> limiter.checkAllowed("1.1.1.1", "admin")).doesNotThrowAnyException();

        clock.advance(Duration.ofHours(1).plusSeconds(1)); // 24 h y 1 s desde el login
        agotarAlUsuario("admin");
        assertThatThrownBy(() -> limiter.checkAllowed("1.1.1.1", "admin"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void laExencionEsDeEseUsuarioYNoDeOtrosEnLaMismaIp() {
        limiter.recordSuccess("1.1.1.1", "admin");
        agotarAlUsuario("viewer");

        assertThatThrownBy(() -> limiter.checkAllowed("1.1.1.1", "viewer"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void laExencionNoCubreElLimitePorIp() {
        limiter.recordSuccess("1.1.1.1", "admin");

        fallar("1.1.1.1", "admin", 5);

        assertThatThrownBy(() -> limiter.checkAllowed("1.1.1.1", "admin"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void elUsuarioDelParSeNormalizaComoEnElResto() {
        limiter.recordSuccess("1.1.1.1", " Admin ");
        agotarAlUsuario("admin");

        assertThatCode(() -> limiter.checkAllowed("1.1.1.1", "ADMIN")).doesNotThrowAnyException();
    }

    @Test
    void losParesConocidosTienenTopeDeMemoriaYSeHaceSitioCuandoCaducan() {
        for (int i = 0; i < LoginRateLimiter.MAX_TRACKED_KEYS + 500; i++) {
            limiter.recordSuccess("10." + (i / 250) + "." + (i % 250) + ".1", "admin");
        }
        assertThat(limiter.knownPairCount()).isEqualTo(LoginRateLimiter.MAX_TRACKED_KEYS);

        clock.advance(Duration.ofHours(25)); // todos caducados: el siguiente purga y entra
        limiter.recordSuccess("200.200.200.200", "admin");
        assertThat(limiter.knownPairCount()).isEqualTo(1);
    }

    // ── Log solo en la transición a bloqueado ─────────────────────────────────────────────────────

    @Test
    void elBloqueoSeRegistraUnaSolaVezAunqueLleguenMuchosIntentosRechazados() {
        fallar("1.1.1.1", "admin", 5);
        for (int i = 0; i < 50; i++) {
            assertThatThrownBy(() -> limiter.checkAllowed("1.1.1.1", "admin"))
                    .isInstanceOf(TooManyRequestsException.class);
        }

        assertThat(avisosDeBloqueo()).isEqualTo(1);
    }

    @Test
    void unBloqueoNuevoTrasLaVentanaSeVuelveARegistrar() {
        fallar("1.1.1.1", "admin", 5);
        assertThatThrownBy(() -> limiter.checkAllowed("1.1.1.1", "admin")).isInstanceOf(TooManyRequestsException.class);

        clock.advance(Duration.ofSeconds(61));
        fallar("1.1.1.1", "admin", 5);
        assertThatThrownBy(() -> limiter.checkAllowed("1.1.1.1", "admin")).isInstanceOf(TooManyRequestsException.class);

        assertThat(avisosDeBloqueo()).isEqualTo(2);
    }

    @Test
    void elLogDelBloqueoNoIncluyeElNombreDeUsuario() {
        for (int i = 0; i < 10; i++) fallar("9.9.9." + i, "victima-\nforjada", 1);
        assertThatThrownBy(() -> limiter.checkAllowed("9.9.9.99", "victima-\nforjada"))
                .isInstanceOf(TooManyRequestsException.class);

        assertThat(avisosDeBloqueo()).isEqualTo(1);
        assertThat(logs.list.get(0).getFormattedMessage()).doesNotContain("victima").doesNotContain("\n");
    }

    @Test
    void sinBloqueoNoSeRegistraNada() {
        fallar("1.1.1.1", "admin", 4);

        assertThat(avisosDeBloqueo()).isZero();
    }
}
