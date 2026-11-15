package com.fran.ppa.contracts.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PpaContractTest {

    private static PpaContract contratoValido() {
        return new PpaContract(
                UUID.randomUUID(), "Iberdrola", PpaType.VIRTUAL, Technology.SOLAR,
                new BigDecimal("50.00"), new BigDecimal("10.00"),
                LocalDate.of(2026, 1, 1), null);
    }

    @Test
    void creaContratoValidoCorrectamente() {
        var c = contratoValido();
        assertThat(c.counterparty()).isEqualTo("Iberdrola");
        assertThat(c.technology()).isEqualTo(Technology.SOLAR);
    }

    @Test
    void lanzaExcepcionCuandoPrecioFijoEsCero() {
        assertThatThrownBy(() -> new PpaContract(
                UUID.randomUUID(), "Acme", PpaType.VIRTUAL, Technology.WIND,
                BigDecimal.ZERO, new BigDecimal("10.00"),
                LocalDate.of(2026, 1, 1), null))
                .isInstanceOf(ContractValidationException.class)
                .hasMessageContaining("precio fijo");
    }

    @Test
    void lanzaExcepcionCuandoCapacidadEsCero() {
        assertThatThrownBy(() -> new PpaContract(
                UUID.randomUUID(), "Acme", PpaType.VIRTUAL, Technology.WIND,
                new BigDecimal("50.00"), BigDecimal.ZERO,
                LocalDate.of(2026, 1, 1), null))
                .isInstanceOf(ContractValidationException.class)
                .hasMessageContaining("capacidad");
    }

    @Test
    void lanzaExcepcionCuandoContraparteEsBlanca() {
        assertThatThrownBy(() -> new PpaContract(
                UUID.randomUUID(), "   ", PpaType.VIRTUAL, Technology.WIND,
                new BigDecimal("50.00"), new BigDecimal("10.00"),
                LocalDate.of(2026, 1, 1), null))
                .isInstanceOf(ContractValidationException.class)
                .hasMessageContaining("contraparte");
    }

    @Test
    void lanzaExcepcionCuandoFechaFinEsAnteriorAInicio() {
        assertThatThrownBy(() -> new PpaContract(
                UUID.randomUUID(), "Acme", PpaType.VIRTUAL, Technology.SOLAR,
                new BigDecimal("50.00"), new BigDecimal("10.00"),
                LocalDate.of(2026, 6, 1), LocalDate.of(2026, 1, 1)))
                .isInstanceOf(ContractValidationException.class);
    }

    @Test
    void aceptaFechaFinNula() {
        var c = contratoValido();
        assertThat(c.endDate()).isNull();
    }
}
