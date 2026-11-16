package com.fran.ppa.settlement.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Genera energía producida hora a hora para un contrato dado. */
public interface ProductionProfileGenerator {

    List<HourlyProduction> generate(EnergySource source, BigDecimal capacityMw,
                                    List<OffsetDateTime> hours, long seed);

    /**
     * Semilla determinista por contrato y día para el perfil eólico.
     * El mismo contractId y day siempre produce la misma semilla;
     * contratos o días distintos producen semillas distintas.
     */
    static long seedFor(UUID contractId, LocalDate day) {
        return contractId.getMostSignificantBits()
               ^ contractId.getLeastSignificantBits()
               ^ day.toEpochDay();
    }
}
