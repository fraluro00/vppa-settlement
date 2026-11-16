package com.fran.ppa.settlement.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Proyección de un contrato con solo los datos que necesita la liquidación. */
public record ContractForSettlement(
        UUID id,
        EnergySource energySource,
        SettlementType settlementType,
        BigDecimal fixedPriceEurMwh,
        BigDecimal capacityMw,
        LocalDate startDate,
        LocalDate endDate) {}
