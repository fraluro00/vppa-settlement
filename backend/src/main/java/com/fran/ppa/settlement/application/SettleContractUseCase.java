package com.fran.ppa.settlement.application;

import com.fran.ppa.settlement.domain.ContractForSettlement;
import com.fran.ppa.settlement.domain.HourlyProduction;
import com.fran.ppa.settlement.domain.HourlySettlementInput;
import com.fran.ppa.settlement.domain.ProductionProfileGenerator;
import com.fran.ppa.settlement.domain.Settlement;
import com.fran.ppa.settlement.domain.SettlementCalculator;
import com.fran.ppa.settlement.domain.SpotHourlyPrice;
import com.fran.ppa.shared.events.SettlementCalculated;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class SettleContractUseCase {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    private final SettlementRepository repository;
    private final SettlementEventPublisher publisher;
    private final ProductionProfileGenerator profileGenerator;
    private final SettlementCalculator calculator;
    private final Clock clock;

    public SettleContractUseCase(SettlementRepository repository,
                                 SettlementEventPublisher publisher,
                                 ProductionProfileGenerator profileGenerator,
                                 SettlementCalculator calculator,
                                 Clock clock) {
        this.repository = repository;
        this.publisher = publisher;
        this.profileGenerator = profileGenerator;
        this.calculator = calculator;
        this.clock = clock;
    }

    @Transactional
    public SettleOutcome settle(ContractForSettlement contract, YearMonth period,
                                List<SpotHourlyPrice> allPrices) {
        var trancheStart = trancheStart(contract, period);
        var trancheEnd = trancheEnd(contract, period);

        if (!trancheStart.isBefore(trancheEnd)) {
            return new SettleOutcome.Skipped(contract.id(), "contrato no activo en el período");
        }

        var trancheStartOffset = trancheStart.toOffsetDateTime();
        var trancheEndOffset = trancheEnd.toOffsetDateTime();
        int expectedHours = (int) ChronoUnit.HOURS.between(trancheStart, trancheEnd);

        var prices = allPrices.stream()
                .filter(p -> !p.hour().isBefore(trancheStartOffset) && p.hour().isBefore(trancheEndOffset))
                .toList();

        Map<LocalDate, List<SpotHourlyPrice>> byDay = prices.stream()
                .collect(Collectors.groupingBy(
                        p -> p.hour().atZoneSameInstant(MADRID).toLocalDate()));

        var inputs = new ArrayList<HourlySettlementInput>();
        BigDecimal totalEnergy = BigDecimal.ZERO;

        for (var entry : byDay.entrySet()) {
            LocalDate day = entry.getKey();
            List<SpotHourlyPrice> dayPrices = entry.getValue();
            long seed = ProductionProfileGenerator.seedFor(contract.id(), day);
            List<OffsetDateTime> dayHours = dayPrices.stream().map(SpotHourlyPrice::hour).toList();
            List<HourlyProduction> production = profileGenerator.generate(
                    contract.energySource(), contract.capacityMw(), dayHours, seed);

            for (int i = 0; i < dayPrices.size(); i++) {
                var spot = dayPrices.get(i).priceEurMwh();
                var energy = production.get(i).energyMwh();
                inputs.add(new HourlySettlementInput(spot, energy));
                totalEnergy = totalEnergy.add(energy);
            }
        }

        var amountEur = calculator.settle(contract.settlementType(), contract.fixedPriceEurMwh(), inputs);

        var now = OffsetDateTime.now(clock);
        var settlement = new Settlement(
                UUID.randomUUID(), contract.id(), period,
                amountEur, totalEnergy,
                prices.size(), expectedHours,
                now);

        var saved = repository.save(settlement);

        publisher.publish(new SettlementCalculated(
                UUID.randomUUID(), "SettlementCalculated", 1,
                now,
                saved.id(), saved.contractId(),
                period.toString(), saved.amountEur(), saved.totalEnergyMwh(),
                saved.hoursSettled(), saved.expectedHours()));

        return new SettleOutcome.Settled(saved);
    }

    private java.time.ZonedDateTime trancheStart(ContractForSettlement contract, YearMonth period) {
        var monthStart = period.atDay(1).atStartOfDay(MADRID);
        var contractStart = contract.startDate().atStartOfDay(MADRID);
        return monthStart.isAfter(contractStart) ? monthStart : contractStart;
    }

    private java.time.ZonedDateTime trancheEnd(ContractForSettlement contract, YearMonth period) {
        var monthEnd = period.plusMonths(1).atDay(1).atStartOfDay(MADRID);
        if (contract.endDate() == null) return monthEnd;
        var contractEnd = contract.endDate().plusDays(1).atStartOfDay(MADRID);
        return monthEnd.isBefore(contractEnd) ? monthEnd : contractEnd;
    }
}
