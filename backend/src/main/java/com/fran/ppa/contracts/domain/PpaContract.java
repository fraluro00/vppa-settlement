package com.fran.ppa.contracts.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/** Contrato PPA. Modelo de dominio sin dependencias de Spring ni JPA. */
public record PpaContract(
        UUID id,
        String counterparty,
        PpaType type,
        BigDecimal fixedPriceEurMwh,
        BigDecimal capacityMw,
        LocalDate startDate,
        LocalDate endDate) {

    public PpaContract {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(type, "type");
        if (fixedPriceEurMwh == null || fixedPriceEurMwh.signum() <= 0) {
            throw new IllegalArgumentException("El precio fijo debe ser positivo");
        }
        if (endDate != null && startDate != null && endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("La fecha de fin no puede ser anterior a la de inicio");
        }
    }
}
