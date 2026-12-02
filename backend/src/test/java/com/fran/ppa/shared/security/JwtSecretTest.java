package com.fran.ppa.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class JwtSecretTest {

    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private final Logger securityLog = (Logger) LoggerFactory.getLogger(SecurityConfig.class);

    @BeforeEach
    void capturarLogs() {
        logs.start();
        securityLog.addAppender(logs);
    }

    @AfterEach
    void soltarLogs() {
        securityLog.detachAppender(logs);
    }

    private long avisos() {
        return logs.list.stream().filter(e -> e.getLevel() == Level.WARN).count();
    }

    @Test
    void unSecretoDe31BytesNoDejaArrancar() {
        assertThatThrownBy(() -> SecurityConfig.jwtKeyFrom("x".repeat(31)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("al menos 32 bytes")
                .hasMessageContaining("tiene 31");
    }

    @Test
    void unSecretoVacioNoDejaArrancar() {
        assertThatThrownBy(() -> SecurityConfig.jwtKeyFrom("")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void unSecretoDe32BytesEsValidoYNoAvisa() {
        assertThatCode(() -> SecurityConfig.jwtKeyFrom("x".repeat(32))).doesNotThrowAnyException();
        assertThat(avisos()).isZero();
    }

    @Test
    void laLongitudSeCuentaEnBytesNoEnCaracteres() {
        var quinceEmojis = "\uD83D\uDD11".repeat(7); // 7 caracteres de 4 bytes = 28 bytes
        assertThat(quinceEmojis.getBytes(StandardCharsets.UTF_8)).hasSize(28);
        assertThatThrownBy(() -> SecurityConfig.jwtKeyFrom(quinceEmojis)).isInstanceOf(IllegalStateException.class);

        var ocho = "\uD83D\uDD11".repeat(8); // 8 caracteres = 32 bytes: vale
        assertThatCode(() -> SecurityConfig.jwtKeyFrom(ocho)).doesNotThrowAnyException();
    }

    @Test
    void elMensajeDeErrorNoRevelaElSecreto() {
        assertThatThrownBy(() -> SecurityConfig.jwtKeyFrom("secreto-corto"))
                .hasMessageNotContaining("secreto-corto");
    }

    @Test
    void elSecretoDeDesarrolloArrancaPeroAvisaDeQueEsPublico() {
        assertThatCode(() -> SecurityConfig.jwtKeyFrom(SecurityConfig.DEV_JWT_SECRET)).doesNotThrowAnyException();

        assertThat(avisos()).isEqualTo(1);
        assertThat(logs.list.get(0).getFormattedMessage()).contains("secreto JWT de desarrollo").contains("JWT_SECRET");
    }

    @Test
    void otroSecretoValidoNoAvisa() {
        SecurityConfig.jwtKeyFrom("otro-secreto-distinto-de-al-menos-32-bytes");

        assertThat(avisos()).isZero();
    }

    @Test
    void laConstanteDelSecretoDeDesarrolloCoincideConElDefaultDeApplicationYml() throws Exception {
        try (var is = JwtSecretTest.class.getClassLoader().getResourceAsStream("application.yml")) {
            var yml = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(yml).contains("${JWT_SECRET:" + SecurityConfig.DEV_JWT_SECRET + "}");
        }
    }

    @Test
    void elPerfilDemoNoTieneSecretoPorDefectoAsiQueNuncaUsaElDeDesarrollo() throws Exception {
        try (var is = JwtSecretTest.class.getClassLoader().getResourceAsStream("application-demo.yml")) {
            assertThat(new String(is.readAllBytes(), StandardCharsets.UTF_8)).contains("${JWT_SECRET}");
        }
    }
}
