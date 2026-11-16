package com.fran.ppa.settlement.application;

import com.fran.ppa.settlement.domain.Settlement;
import com.fran.ppa.settlement.domain.SpotHourlyPrice;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class RunSettlementUseCase {

    private static final Logger log = LoggerFactory.getLogger(RunSettlementUseCase.class);

    private final SettlementContractPort contractPort;
    private final SettlementPricePort pricePort;
    private final SettleContractUseCase settleContractUseCase;

    public RunSettlementUseCase(SettlementContractPort contractPort,
                                SettlementPricePort pricePort,
                                SettleContractUseCase settleContractUseCase) {
        this.contractPort = contractPort;
        this.pricePort = pricePort;
        this.settleContractUseCase = settleContractUseCase;
    }

    public record RunResult(YearMonth period, List<Settlement> settled, List<SkippedItem> skipped) {}

    public record SkippedItem(UUID contractId, String reason) {}

    public RunResult run(YearMonth period) {
        List<SpotHourlyPrice> allPrices = pricePort.findByPeriod(period);
        if (allPrices.isEmpty()) {
            throw new NoSettlementPricesException(period);
        }

        var contracts = contractPort.findAll();
        var settled = new ArrayList<Settlement>();
        var skipped = new ArrayList<SkippedItem>();

        for (var contract : contracts) {
            try {
                var outcome = settleContractUseCase.settle(contract, period, allPrices);
                switch (outcome) {
                    case SettleOutcome.Settled s -> settled.add(s.settlement());
                    case SettleOutcome.Skipped sk -> skipped.add(new SkippedItem(sk.contractId(), sk.reason()));
                }
            } catch (Exception e) {
                log.error("Error liquidando contrato {}", contract.id(), e);
                skipped.add(new SkippedItem(contract.id(), "error interno"));
            }
        }

        return new RunResult(period, settled, skipped);
    }
}
