package com.fran.ppa.settlement.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fran.ppa.settlement.domain.ContractForSettlement;
import com.fran.ppa.settlement.domain.EnergySource;
import com.fran.ppa.settlement.domain.SyntheticProductionProfileGenerator;
import com.fran.ppa.settlement.domain.Settlement;
import com.fran.ppa.settlement.domain.SettlementCalculator;
import com.fran.ppa.settlement.domain.SettlementType;
import com.fran.ppa.settlement.domain.SpotHourlyPrice;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RunSettlementUseCaseTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-20T10:00:00Z"), ZoneId.of("UTC"));
    private static final UUID CONTRATO_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID CONTRATO_B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID CONTRATO_C = UUID.fromString("00000000-0000-0000-0000-00000000000c");

    @Test
    void sinPreciosLanzaNoSettlementPricesException() {
        var contractPort = (SettlementContractPort) List::of;
        SettlementPricePort pricePort = period -> List.of();
        var settleUseCase = new SettleContractUseCase(
                new NullSettlementRepository(), e -> {}, new SyntheticProductionProfileGenerator(),
                new SettlementCalculator(), CLOCK);

        var runUseCase = new RunSettlementUseCase(contractPort, pricePort, settleUseCase);

        assertThatThrownBy(() -> runUseCase.run(YearMonth.of(2026, 11)))
                .isInstanceOf(NoSettlementPricesException.class);
    }

    @Test
    void tresContratosUnoFallaOtroNoActivoYUnoSeLiquida() {
        var contractA = contrato(CONTRATO_A, LocalDate.of(2026, 1, 1), null);           // falla
        var contractB = contrato(CONTRATO_B, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 10, 31)); // no activo
        var contractC = contrato(CONTRATO_C, LocalDate.of(2026, 1, 1), null);           // se liquida

        SettlementContractPort contractPort = () -> List.of(contractA, contractB, contractC);
        SettlementPricePort pricePort = period -> List.of(
                new SpotHourlyPrice(OffsetDateTime.parse("2026-11-10T00:00:00+01:00"), new BigDecimal("40")));

        var settleStub = new SettleContractUseCase(
                new NullSettlementRepository(), e -> {}, new SyntheticProductionProfileGenerator(),
                new SettlementCalculator(), CLOCK) {
            @Override
            public SettleOutcome settle(ContractForSettlement contract, YearMonth period, List<SpotHourlyPrice> allPrices) {
                if (contract.id().equals(CONTRATO_A)) throw new RuntimeException("explota");
                if (contract.id().equals(CONTRATO_B)) return new SettleOutcome.Skipped(contract.id(), "contrato no activo en el período");
                return new SettleOutcome.Settled(new Settlement(
                        UUID.randomUUID(), contract.id(), period,
                        new BigDecimal("100.00"), new BigDecimal("10.00"),
                        1, 1, OffsetDateTime.now(CLOCK)));
            }
        };

        var runUseCase = new RunSettlementUseCase(contractPort, pricePort, settleStub);

        var result = runUseCase.run(YearMonth.of(2026, 11));

        assertThat(result.settled()).hasSize(1);
        assertThat(result.settled().get(0).contractId()).isEqualTo(CONTRATO_C);
        assertThat(result.skipped()).hasSize(2);
        assertThat(result.skipped()).anySatisfy(s -> {
            assertThat(s.contractId()).isEqualTo(CONTRATO_A);
            assertThat(s.reason()).isEqualTo("error interno");
        });
        assertThat(result.skipped()).anySatisfy(s -> {
            assertThat(s.contractId()).isEqualTo(CONTRATO_B);
            assertThat(s.reason()).isEqualTo("contrato no activo en el período");
        });
    }

    private static ContractForSettlement contrato(UUID id, LocalDate start, LocalDate end) {
        return new ContractForSettlement(
                id, EnergySource.SOLAR, SettlementType.VIRTUAL,
                new BigDecimal("50"), new BigDecimal("10.00"),
                start, end);
    }

    private static final class NullSettlementRepository implements SettlementRepository {
        @Override
        public Settlement save(Settlement s) {
            return s;
        }

        @Override
        public com.fran.ppa.shared.PageResult<Settlement> findByContractId(UUID contractId, com.fran.ppa.shared.PageQuery query) {
            throw new UnsupportedOperationException();
        }
    }
}
