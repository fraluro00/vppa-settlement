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
    private final LoginRateLimiter limiter = new LoginRateLimiter(clock, Duration.ofMinutes(1), 5, 10, Duration.ofHours(24),
            LoginRateLimiter.DEFAULT_MAX_TRACKED_KEYS);

    private void fallar(String ip, String usuario, int veces) {
        for (int i = 0; i < veces; i++) {
            limiter.acquire(ip, usuario);
        }
    }

    @Test
    void cincoFallosDesdeUnaIpSonPermitidosYElSextoIntentoSeBloquea() {
        fallar("1.1.1.1", "admin", 5);

        assertThatThrownBy(() -> limiter.acquire("1.1.1.1", "admin"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void elBloqueoDeUnaIpNoAfectaAOtraIpNiAOtroUsuario() {
        fallar("1.1.1.1", "admin", 5);

        assertThatCode(() -> limiter.acquire("2.2.2.2", "viewer")).doesNotThrowAnyException();
    }

    @Test
    void diezFallosContraUnUsuarioDesdeIpDistintasBloqueanEseUsuario() {
        for (int i = 0; i < 10; i++) fallar("10.0.0." + i, "admin", 1);

        assertThatThrownBy(() -> limiter.acquire("10.0.0.99", "admin"))
                .isInstanceOf(TooManyRequestsException.class);
        assertThatCode(() -> limiter.acquire("10.0.0.99", "viewer")).doesNotThrowAnyException();
    }

    @Test
    void nueveFallosContraUnUsuarioDesdeIpDistintasNoLoBloquean() {
        for (int i = 0; i < 9; i++) fallar("10.0.0." + i, "admin", 1);

        assertThatCode(() -> limiter.acquire("10.0.0.99", "admin")).doesNotThrowAnyException();
    }

    @Test
    void elUsuarioSeNormalizaParaQueMayusculasYEspaciosNoEvitenElLimite() {
        for (int i = 0; i < 5; i++) fallar("10.0.0." + i, i % 2 == 0 ? "Admin" : " admin ", 2);

        assertThatThrownBy(() -> limiter.acquire("10.0.0.99", "ADMIN"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void unLoginCorrectoReiniciaLosContadoresDeEsaIpYEseUsuario() {
        fallar("1.1.1.1", "admin", 4);
        limiter.recordSuccess("1.1.1.1", "admin");

        fallar("1.1.1.1", "admin", 4); // otros cuatro: sin el reinicio ya estaría bloqueado
        assertThatCode(() -> limiter.acquire("1.1.1.1", "admin")).doesNotThrowAnyException();
    }

    @Test
    void unLoginCorrectoReiniciaElContadorDelUsuarioAunqueLosFallosVinieranDeOtrasIp() {
        for (int i = 0; i < 8; i++) fallar("10.0.0." + i, "admin", 1);
        limiter.recordSuccess("10.0.0.50", "admin");

        for (int i = 0; i < 8; i++) fallar("10.0.1." + i, "admin", 1); // sin el reinicio serían 16 ≥ 10
        assertThatCode(() -> limiter.acquire("10.0.2.1", "admin")).doesNotThrowAnyException();
    }

    @Test
    void unLoginCorrectoNoReiniciaLosContadoresDeOtrosUsuariosNiOtrasIp() {
        fallar("1.1.1.1", "viewer", 5);
        limiter.recordSuccess("2.2.2.2", "admin");

        assertThatThrownBy(() -> limiter.acquire("1.1.1.1", "viewer"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void pasadaLaVentanaSeVuelvePoderIntentar() {
        fallar("1.1.1.1", "admin", 5);

        clock.advance(Duration.ofSeconds(60));

        assertThatCode(() -> limiter.acquire("1.1.1.1", "admin")).doesNotThrowAnyException();
    }

    @Test
    void justoAntesDeCumplirseLaVentanaSigueBloqueado() {
        fallar("1.1.1.1", "admin", 5);

        clock.advance(Duration.ofSeconds(59));

        assertThatThrownBy(() -> limiter.acquire("1.1.1.1", "admin"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void laVentanaEsDeslizanteYLosFallosAntiguosDejanDeContar() {
        fallar("1.1.1.1", "admin", 3);
        clock.advance(Duration.ofSeconds(40));
        fallar("1.1.1.1", "admin", 2); // 5 en total, pero 3 de ellos caducan a los 60 s
        assertThatThrownBy(() -> limiter.acquire("1.1.1.1", "admin"))
                .isInstanceOf(TooManyRequestsException.class);

        clock.advance(Duration.ofSeconds(21)); // los 3 primeros ya tienen más de 60 s

        assertThatCode(() -> limiter.acquire("1.1.1.1", "admin")).doesNotThrowAnyException();
    }

    @Test
    void elTiempoDeEsperaEsLoQueFaltaParaQueCaduqueElFalloMasAntiguo() {
        fallar("1.1.1.1", "admin", 5);
        clock.advance(Duration.ofSeconds(20));

        assertThatThrownBy(() -> limiter.acquire("1.1.1.1", "admin"))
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
        for (int i = 0; i < 10; i++) limiter.acquire("9.9.9." + i, "admin"); // usuario libre en 60 s
        clock.advance(Duration.ofSeconds(30));
        for (int i = 0; i < 5; i++) limiter.acquire("1.1.1.1", "otro"); // IP libre en 60 s desde ahora

        assertThatThrownBy(() -> limiter.acquire("1.1.1.1", "admin"))
                .isInstanceOfSatisfying(TooManyRequestsException.class,
                        e -> assertThat(e.getRetryAfterSeconds()).isEqualTo(60));
    }

    @Test
    void unIntentoBloqueadoNoAlargaElBloqueo() {
        fallar("1.1.1.1", "admin", 5);
        clock.advance(Duration.ofSeconds(30));
        for (int i = 0; i < 20; i++) {
            assertThatThrownBy(() -> limiter.acquire("1.1.1.1", "admin"))
                    .isInstanceOf(TooManyRequestsException.class);
        }

        clock.advance(Duration.ofSeconds(30));

        assertThatCode(() -> limiter.acquire("1.1.1.1", "admin")).doesNotThrowAnyException();
    }

    // ── Tope de memoria (con un tope pequeño, para que los tests sean baratos) ────────────────────

    private static final int TOPE = 20;

    private LoginRateLimiter conTope() {
        return new LoginRateLimiter(clock, Duration.ofMinutes(1), 5, 10, Duration.ofHours(24), TOPE);
    }

    @Test
    void laMemoriaTieneUnTopeAunqueSeInventenIpYUsuarios() {
        var acotado = conTope();
        for (int i = 0; i < TOPE + 50; i++) acotado.acquire("ip-" + i, "usuario-" + i);

        assertThat(acotado.trackedIpCount()).isEqualTo(TOPE);
        assertThat(acotado.trackedUsernameCount()).isEqualTo(TOPE);
    }

    @Test
    void conLaTablaLlenaLasClavesNuevasNoSeRegistranYCuandoCaducanSeHaceSitio() {
        var acotado = conTope();
        for (int i = 0; i < TOPE; i++) acotado.acquire("ip-" + i, "usuario-" + i);

        // Límite aceptado (ADR 0007): sin sitio, una IP y un usuario nuevos no quedan registrados y no se frenan.
        for (int i = 0; i < 10; i++) {
            assertThatCode(() -> acotado.acquire("ip-fresca", "usuario-fresco")).doesNotThrowAnyException();
        }
        assertThat(acotado.trackedIpCount()).isEqualTo(TOPE);

        clock.advance(Duration.ofMinutes(2)); // todo caduca: el siguiente purga y entra
        acotado.acquire("ip-nueva", "usuario-nuevo");
        assertThat(acotado.trackedIpCount()).isEqualTo(1);
        assertThat(acotado.trackedUsernameCount()).isEqualTo(1);
    }

    @Test
    void unaClaveYaRegistradaSigueContandoConLaTablaLlena() {
        var acotado = conTope();
        for (int i = 0; i < TOPE; i++) acotado.acquire("ip-" + i, "usuario-" + i);

        for (int i = 0; i < 4; i++) acotado.acquire("ip-0", "usuario-0"); // 5 fallos en total desde esa IP

        assertThatThrownBy(() -> acotado.acquire("ip-0", "usuario-0")).isInstanceOf(TooManyRequestsException.class);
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

        assertThatCode(() -> limiter.acquire("1.1.1.1", "admin")).doesNotThrowAnyException();
        assertThatThrownBy(() -> limiter.acquire("2.2.2.2", "admin"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void laExencionSoloVale24Horas() {
        limiter.recordSuccess("1.1.1.1", "admin");
        clock.advance(Duration.ofHours(23));
        agotarAlUsuario("admin");
        assertThatCode(() -> limiter.acquire("1.1.1.1", "admin")).doesNotThrowAnyException();

        clock.advance(Duration.ofHours(1).plusSeconds(1)); // 24 h y 1 s desde el login
        agotarAlUsuario("admin");
        assertThatThrownBy(() -> limiter.acquire("1.1.1.1", "admin"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void laExencionEsDeEseUsuarioYNoDeOtrosEnLaMismaIp() {
        limiter.recordSuccess("1.1.1.1", "admin");
        agotarAlUsuario("viewer");

        assertThatThrownBy(() -> limiter.acquire("1.1.1.1", "viewer"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void laExencionNoCubreElLimitePorIp() {
        limiter.recordSuccess("1.1.1.1", "admin");

        fallar("1.1.1.1", "admin", 5);

        assertThatThrownBy(() -> limiter.acquire("1.1.1.1", "admin"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void elUsuarioDelParSeNormalizaComoEnElResto() {
        limiter.recordSuccess("1.1.1.1", " Admin ");
        agotarAlUsuario("admin");

        assertThatCode(() -> limiter.acquire("1.1.1.1", "ADMIN")).doesNotThrowAnyException();
    }

    @Test
    void losParesConocidosTienenTopeDeMemoriaYSeHaceSitioCuandoCaducan() {
        var acotado = conTope();
        for (int i = 0; i < TOPE + 50; i++) acotado.recordSuccess("ip-" + i, "admin");
        assertThat(acotado.knownPairCount()).isEqualTo(TOPE);

        clock.advance(Duration.ofHours(25)); // todos caducados: el siguiente purga y entra
        acotado.recordSuccess("200.200.200.200", "admin");
        assertThat(acotado.knownPairCount()).isEqualTo(1);
    }

    // ── Log solo en la transición a bloqueado ─────────────────────────────────────────────────────

    @Test
    void elBloqueoSeRegistraUnaSolaVezAunqueLleguenMuchosIntentosRechazados() {
        fallar("1.1.1.1", "admin", 5);
        for (int i = 0; i < 50; i++) {
            assertThatThrownBy(() -> limiter.acquire("1.1.1.1", "admin"))
                    .isInstanceOf(TooManyRequestsException.class);
        }

        assertThat(avisosDeBloqueo()).isEqualTo(1);
    }

    @Test
    void unBloqueoNuevoTrasLaVentanaSeVuelveARegistrar() {
        fallar("1.1.1.1", "admin", 5);
        assertThatThrownBy(() -> limiter.acquire("1.1.1.1", "admin")).isInstanceOf(TooManyRequestsException.class);

        clock.advance(Duration.ofSeconds(61));
        fallar("1.1.1.1", "admin", 5);
        assertThatThrownBy(() -> limiter.acquire("1.1.1.1", "admin")).isInstanceOf(TooManyRequestsException.class);

        assertThat(avisosDeBloqueo()).isEqualTo(2);
    }

    @Test
    void elLogDelBloqueoNoIncluyeElNombreDeUsuario() {
        for (int i = 0; i < 10; i++) fallar("9.9.9." + i, "victima-\nforjada", 1);
        assertThatThrownBy(() -> limiter.acquire("9.9.9.99", "victima-\nforjada"))
                .isInstanceOf(TooManyRequestsException.class);

        assertThat(avisosDeBloqueo()).isEqualTo(1);
        assertThat(logs.list.get(0).getFormattedMessage()).doesNotContain("victima").doesNotContain("\n");
    }

    @Test
    void sinBloqueoNoSeRegistraNada() {
        fallar("1.1.1.1", "admin", 4);

        assertThat(avisosDeBloqueo()).isZero();
    }

    // ── El log de bloqueos con su registro lleno ─────────────────────────────────────────────────

    /** Un fallo basta para bloquear y el registro de bloqueos admite 3 entradas. */
    private LoginRateLimiter conRegistroDeTres() {
        return new LoginRateLimiter(clock, Duration.ofMinutes(1), 1, 1, Duration.ofHours(24), 3);
    }

    private static void rechazar(LoginRateLimiter limitador, String ip, String usuario) {
        assertThatThrownBy(() -> limitador.acquire(ip, usuario)).isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void conElRegistroLlenoNoSeEscribeUnAvisoPorPeticionSinoUnoSoloDeTablaLlena() {
        var limitador = conRegistroDeTres();
        limitador.acquire("ip-1", "u-1");
        rechazar(limitador, "ip-1", "u-1"); // bloquea la IP y el usuario: 2 entradas, 2 avisos
        limitador.acquire("ip-2", "u-2");
        rechazar(limitador, "ip-2", "u-2"); // la IP entra (3 de 3, 1 aviso); el usuario ya no cabe: aviso de tabla llena
        assertThat(avisosDeBloqueo()).isEqualTo(4);

        limitador.acquire("ip-3", "u-3");
        for (int i = 0; i < 50; i++) rechazar(limitador, "ip-3", "u-3"); // sin sitio: no se escribe nada más

        assertThat(avisosDeBloqueo()).isEqualTo(4);
        assertThat(logs.list.get(3).getFormattedMessage()).contains("registro de bloqueos").contains("lleno");
    }

    @Test
    void cuandoCaducanLasEntradasVuelveAHaberSitioYSeRegistraDeNuevo() {
        var limitador = conRegistroDeTres();
        limitador.acquire("ip-1", "u-1");
        rechazar(limitador, "ip-1", "u-1");
        limitador.acquire("ip-2", "u-2");
        rechazar(limitador, "ip-2", "u-2");
        assertThat(avisosDeBloqueo()).isEqualTo(4);

        clock.advance(Duration.ofMinutes(2)); // caducan los bloqueos y los fallos
        limitador.acquire("ip-4", "u-4");
        rechazar(limitador, "ip-4", "u-4");

        assertThat(avisosDeBloqueo()).isEqualTo(6); // IP y usuario, registrados con normalidad
    }

    @Test
    void elAvisoDeTablaLlenaSeRepiteSiSeVuelveALlenarDespuesDeHaberHechoSitio() {
        var limitador = conRegistroDeTres();
        limitador.acquire("ip-1", "u-1");
        rechazar(limitador, "ip-1", "u-1");
        limitador.acquire("ip-2", "u-2");
        rechazar(limitador, "ip-2", "u-2");
        clock.advance(Duration.ofMinutes(2));
        limitador.acquire("ip-4", "u-4");
        rechazar(limitador, "ip-4", "u-4"); // 2 entradas
        limitador.acquire("ip-5", "u-5");
        rechazar(limitador, "ip-5", "u-5"); // otra IP (3 de 3) y la tabla se llena otra vez

        assertThat(logs.list.stream().filter(e -> e.getFormattedMessage().contains("registro de bloqueos")).count())
                .isEqualTo(2);
    }
}

