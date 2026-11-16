package com.fran.ppa.notifications.domain;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/** Alerta de precio por umbral. Modelo de dominio sin dependencias de Spring ni JPA. */
public record PriceAlert(
        UUID id,
        String owner,
        BigDecimal thresholdEurMwh,
        AlertDirection direction,
        boolean active) {

    public PriceAlert {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(direction, "direction");
        if (owner == null || owner.isBlank()) {
            throw new AlertValidationException("El propietario no puede estar vacío");
        }
        Objects.requireNonNull(thresholdEurMwh, "thresholdEurMwh");
    }
}
