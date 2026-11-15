package com.fran.ppa.contracts.application;

import com.fran.ppa.contracts.domain.PpaType;
import com.fran.ppa.contracts.domain.Technology;
import java.math.BigDecimal;
import java.time.LocalDate;

public record CreateContractCommand(
        String counterparty,
        PpaType type,
        Technology technology,
        BigDecimal fixedPriceEurMwh,
        BigDecimal capacityMw,
        LocalDate startDate,
        LocalDate endDate) {}
