package com.fran.ppa.settlement.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class SettlementCalculatorTest {

    private final SettlementCalculator calculator = new SettlementCalculator();

    private static HourlySettlementInput hour(String spot, String mwh) {
        return new HourlySettlementInput(new BigDecimal(spot), new BigDecimal(mwh));
    }

    @Test
    void compradorPagaCuandoElMercadoQuedaPorDebajoDelPrecioFijo() {
        var result = calculator.settle(new BigDecimal("50"), List.of(hour("40", "10"), hour("30", "5")));
        assertThat(result).isEqualByComparingTo("200.00");
    }

    @Test
    void productorPagaCuandoElMercadoSuperaElPrecioFijo() {
        var result = calculator.settle(new BigDecimal("50"), List.of(hour("80", "10")));
        assertThat(result).isEqualByComparingTo("-300.00");
    }

    @Test
    void horasSinProduccionNoSuman() {
        var result = calculator.settle(new BigDecimal("50"), List.of(hour("10", "0")));
        assertThat(result).isEqualByComparingTo("0.00");
    }

    @Test
    void preciosNegativosSeLiquidanIgual() {
        var result = calculator.settle(new BigDecimal("50"), List.of(hour("-5", "2")));
        assertThat(result).isEqualByComparingTo("110.00");
    }
}
