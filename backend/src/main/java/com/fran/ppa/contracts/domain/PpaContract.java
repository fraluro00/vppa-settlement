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
        Technology technology,
        BigDecimal fixedPriceEurMwh,
        BigDecimal capacityMw,
        LocalDate startDate,
        LocalDate endDate) {

    public PpaContract {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(technology, "technology");
        if (counterparty == null || counterparty.isBlank()) {
            throw new ContractValidationException("La contraparte no puede estar vacía");
        }
        if (fixedPriceEurMwh == null || fixedPriceEurMwh.signum() <= 0) {
            throw new ContractValidationException("El precio fijo debe ser positivo");
        }
        if (capacityMw == null || capacityMw.signum() <= 0) {
            throw new ContractValidationException("La capacidad debe ser positiva");
        }
        if (endDate != null && startDate != null && endDate.isBefore(startDate)) {
            throw new ContractValidationException("La fecha de fin no puede ser anterior a la de inicio");
        }
    }
}
