package com.fran.ppa.notifications.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AlertEvaluatorTest {

    private final AlertEvaluator evaluator = new AlertEvaluator();

    private static PriceAlert alerta(AlertDirection dir, String threshold, boolean active) {
        return new PriceAlert(UUID.randomUUID(), "demo",
                new BigDecimal(threshold), dir, active);
    }

    @Test
    void alertaAboveSaltaCuandoPrecioSuperaUmbral() {
        var alerta = alerta(AlertDirection.ABOVE, "50.00", true);
        assertThat(evaluator.evaluate(new BigDecimal("55.00"), List.of(alerta))).hasSize(1);
    }

    @Test
    void alertaAboveSaltaCuandoPrecioEsIgualAlUmbral() {
        var alerta = alerta(AlertDirection.ABOVE, "50.00", true);
        assertThat(evaluator.evaluate(new BigDecimal("50.00"), List.of(alerta))).hasSize(1);
    }

    @Test
    void alertaAboveNoSaltaCuandoPrecioEsMenorAlUmbral() {
        var alerta = alerta(AlertDirection.ABOVE, "50.00", true);
        assertThat(evaluator.evaluate(new BigDecimal("45.00"), List.of(alerta))).isEmpty();
    }

    @Test
    void alertaBelowSaltaCuandoPrecioEsMenorAlUmbral() {
        var alerta = alerta(AlertDirection.BELOW, "50.00", true);
        assertThat(evaluator.evaluate(new BigDecimal("45.00"), List.of(alerta))).hasSize(1);
    }

    @Test
    void alertaBelowSaltaCuandoPrecioEsIgualAlUmbral() {
        var alerta = alerta(AlertDirection.BELOW, "50.00", true);
        assertThat(evaluator.evaluate(new BigDecimal("50.00"), List.of(alerta))).hasSize(1);
    }

    @Test
    void alertaBelowConUmbralCeroSaltaCuandoPrecioEsCero() {
        var alerta = alerta(AlertDirection.BELOW, "0.00", true);
        assertThat(evaluator.evaluate(new BigDecimal("0.00"), List.of(alerta))).hasSize(1);
    }

    @Test
    void alertaBelowConUmbralNegativoSaltaCuandoPrecioEsMenor() {
        var alerta = alerta(AlertDirection.BELOW, "-5.00", true);
        assertThat(evaluator.evaluate(new BigDecimal("-10.00"), List.of(alerta))).hasSize(1);
    }

    @Test
    void alertaInactivaNoSaltaAunquePrecioSuperaUmbral() {
        var alerta = alerta(AlertDirection.ABOVE, "50.00", false);
        assertThat(evaluator.evaluate(new BigDecimal("99.00"), List.of(alerta))).isEmpty();
    }

    @Test
    void soloDevuelveAlertasDisparadas() {
        var saltaAbove = alerta(AlertDirection.ABOVE, "50.00", true);
        var noSaltaAbove = alerta(AlertDirection.ABOVE, "80.00", true);
        var saltaBelow = alerta(AlertDirection.BELOW, "60.00", true);
        var inactiva = alerta(AlertDirection.ABOVE, "50.00", false);

        var resultado = evaluator.evaluate(new BigDecimal("55.00"),
                List.of(saltaAbove, noSaltaAbove, saltaBelow, inactiva));

        assertThat(resultado).containsExactlyInAnyOrder(saltaAbove, saltaBelow);
    }
}
