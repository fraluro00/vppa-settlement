package com.fran.ppa.notifications.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PriceAlertTest {

    @Test
    void creaAlertaValidaCorrectamente() {
        var alert = new PriceAlert(UUID.randomUUID(), "demo",
                new BigDecimal("50.00"), AlertDirection.ABOVE, true);
        assertThat(alert.owner()).isEqualTo("demo");
        assertThat(alert.direction()).isEqualTo(AlertDirection.ABOVE);
        assertThat(alert.active()).isTrue();
    }

    @Test
    void lanzaExcepcionCuandoOwnerEsBlanco() {
        assertThatThrownBy(() -> new PriceAlert(UUID.randomUUID(), "   ",
                new BigDecimal("50.00"), AlertDirection.ABOVE, true))
                .isInstanceOf(AlertValidationException.class);
    }

    @Test
    void aceptaUmbralCero() {
        var alert = new PriceAlert(UUID.randomUUID(), "demo",
                BigDecimal.ZERO, AlertDirection.BELOW, true);
        assertThat(alert.thresholdEurMwh()).isEqualByComparingTo(BigDecimal.ZERO);
    }
}
