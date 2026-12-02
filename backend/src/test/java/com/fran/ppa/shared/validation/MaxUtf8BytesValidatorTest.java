package com.fran.ppa.shared.validation;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

class MaxUtf8BytesValidatorTest {

    private record Clave(@MaxUtf8Bytes(72) String valor) {}

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private boolean valida(String valor) {
        return validator.validate(new Clave(valor)).isEmpty();
    }

    @Test
    void nuloEsValidoPorqueEsoLoDecideNotNull() {
        assertThat(valida(null)).isTrue();
    }

    @Test
    void asciiEnElLimiteEsValidoYUnByteDeMasNo() {
        assertThat(valida("a".repeat(72))).isTrue();
        assertThat(valida("a".repeat(73))).isFalse();
    }

    @Test
    void cuentaBytesNoCaracteresConAcentos() {
        // «é» ocupa 2 bytes: 36 caracteres = 72 bytes; 37 caracteres = 74 bytes.
        assertThat(valida("é".repeat(36))).isTrue();
        assertThat(valida("é".repeat(37))).isFalse();
    }

    @Test
    void cuentaBytesConCaracteresDeTresBytes() {
        // «€» ocupa 3 bytes: 24 caracteres = 72 bytes; 25 = 75 bytes.
        assertThat(valida("€".repeat(24))).isTrue();
        assertThat(valida("€".repeat(25))).isFalse();
    }

    @Test
    void cuentaBytesConEmojisDeCuatroBytes() {
        // «😀» ocupa 4 bytes (y 2 unidades UTF-16): 18 emojis = 72 bytes; 19 = 76 bytes.
        assertThat(valida("😀".repeat(18))).isTrue();
        assertThat(valida("😀".repeat(19))).isFalse();
    }

    @Test
    void unaCadenaConPocosCaracteresPeroMuchosBytesSuperaElLimite() {
        var texto = "日本語".repeat(9) + "é"; // 27 caracteres, 81 bytes
        assertThat(texto.length()).isLessThan(72);
        assertThat(valida(texto)).isFalse();
    }

    @Test
    void mezclaDeTamanosEnElLimiteExacto() {
        // 30 ASCII (30) + 14 «é» (28) + 4 «€» (12) + 0 = 70; dos ASCII más = 72.
        var texto = "a".repeat(30) + "é".repeat(14) + "€".repeat(4) + "bb";
        assertThat(texto.getBytes(java.nio.charset.StandardCharsets.UTF_8)).hasSize(72);
        assertThat(valida(texto)).isTrue();
        assertThat(valida(texto + "c")).isFalse();
    }

    @Test
    void elMensajeIndicaElLimite() {
        var violaciones = validator.validate(new Clave("a".repeat(73)));
        assertThat(violaciones).singleElement().extracting("message")
                .isEqualTo("no puede ocupar más de 72 bytes en UTF-8");
    }
}
