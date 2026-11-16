package com.fran.ppa.settlement.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.fran.ppa.settlement.domain.ContractForSettlement;
import com.fran.ppa.settlement.domain.EnergySource;
import com.fran.ppa.settlement.domain.HourlyProduction;
import com.fran.ppa.settlement.domain.ProductionProfileGenerator;
import com.fran.ppa.settlement.domain.SyntheticProductionProfileGenerator;
import com.fran.ppa.settlement.domain.Settlement;
import com.fran.ppa.settlement.domain.SettlementCalculator;
import com.fran.ppa.settlement.domain.SettlementType;
import com.fran.ppa.settlement.domain.SpotHourlyPrice;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import com.fran.ppa.shared.events.SettlementCalculated;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class SettleContractUseCaseTest {

    private static final UUID CONTRATO_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-20T10:00:00Z"), ZoneId.of("UTC"));

    private final FakeSettlementRepository repo = new FakeSettlementRepository();
    private final FakeSettlementEventPublisher publisher = new FakeSettlementEventPublisher();
    private final SettlementCalculator calculator = new SettlementCalculator();

    // ── Tests 1 y 2: fake generator 1.00 MWh/h, importe calculado a mano ─────

    @Test
    void liquidaContratoVirtualConImporteCalculadoAMano() {
        var useCase = new SettleContractUseCase(repo, publisher, new FakeUnitProfileGenerator(), calculator, CLOCK);
        var contract = contrato(SettlementType.VIRTUAL, LocalDate.of(2026, 11, 1), null);
        var period = YearMonth.of(2026, 11);
        var prices = preciosConstantes(horasDeDia(LocalDate.of(2026, 11, 10)), "40");

        var outcome = useCase.settle(contract, period, prices);

        var settled = (SettleOutcome.Settled) outcome;
        assertThat(settled.settlement().amountEur()).isEqualByComparingTo(new BigDecimal("240.00"));
        assertThat(settled.settlement().hoursSettled()).isEqualTo(24);
        assertThat(repo.saved).hasSize(1);
        assertThat(publisher.events).hasSize(1);
    }

    @Test
    void liquidaContratoPayAsProducedConImporteCalculadoAMano() {
        var useCase = new SettleContractUseCase(repo, publisher, new FakeUnitProfileGenerator(), calculator, CLOCK);
        var contract = contrato(SettlementType.PAY_AS_PRODUCED, LocalDate.of(2026, 11, 1), null);
        var period = YearMonth.of(2026, 11);
        var prices = preciosConstantes(horasDeDia(LocalDate.of(2026, 11, 10)), "40");

        var outcome = useCase.settle(contract, period, prices);

        var settled = (SettleOutcome.Settled) outcome;
        assertThat(settled.settlement().amountEur()).isEqualByComparingTo(new BigDecimal("1200.00"));
        assertThat(settled.settlement().hoursSettled()).isEqualTo(24);
    }

    // ── Tests 3 y 3b: generador real ─────────────────────────────────────────

    @Test
    void liquidaConHuecosYRepiteConMasPrecios() {
        var useCase = new SettleContractUseCase(repo, publisher, new SyntheticProductionProfileGenerator(), calculator, CLOCK);
        var contract = new ContractForSettlement(
                CONTRATO_ID, EnergySource.WIND, SettlementType.VIRTUAL,
                new BigDecimal("50"), new BigDecimal("10.00"),
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 2));
        var period = YearMonth.of(2026, 11);

        var dia1 = horasDeDia(LocalDate.of(2026, 11, 1));                     // 24 h
        var dia2Parcial = horasDeDia(LocalDate.of(2026, 11, 2)).subList(0, 20); // 20 h
        var dia2Completo = horasDeDia(LocalDate.of(2026, 11, 2));             // 24 h

        var preciosRun1 = preciosConstantes(Stream.concat(dia1.stream(), dia2Parcial.stream()).toList(), "40");
        var preciosRun2 = preciosConstantes(Stream.concat(dia1.stream(), dia2Completo.stream()).toList(), "40");

        var run1 = (SettleOutcome.Settled) useCase.settle(contract, period, preciosRun1);
        var run2 = (SettleOutcome.Settled) useCase.settle(contract, period, preciosRun2);

        assertThat(run1.settlement().hoursSettled()).isEqualTo(44);
        assertThat(run1.settlement().expectedHours()).isEqualTo(48);
        assertThat(run1.settlement().complete()).isFalse();

        assertThat(run2.settlement().hoursSettled()).isEqualTo(48);
        assertThat(run2.settlement().expectedHours()).isEqualTo(48);
        assertThat(run2.settlement().complete()).isTrue();

        assertThat(run2.settlement().amountEur()).isGreaterThan(run1.settlement().amountEur());
    }

    @Test
    void mismaEntradaMismoResultado() {
        var useCase = new SettleContractUseCase(repo, publisher, new SyntheticProductionProfileGenerator(), calculator, CLOCK);
        var contract = new ContractForSettlement(
                CONTRATO_ID, EnergySource.WIND, SettlementType.VIRTUAL,
                new BigDecimal("50"), new BigDecimal("10.00"),
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 2));
        var period = YearMonth.of(2026, 11);
        var hours = Stream.concat(
                horasDeDia(LocalDate.of(2026, 11, 1)).stream(),
                horasDeDia(LocalDate.of(2026, 11, 2)).stream()).toList();
        var prices = preciosConstantes(hours, "40");

        var a = (SettleOutcome.Settled) useCase.settle(contract, period, prices);
        var b = (SettleOutcome.Settled) useCase.settle(contract, period, prices);

        assertThat(a.settlement().totalEnergyMwh()).isEqualByComparingTo(b.settlement().totalEnergyMwh());
        assertThat(a.settlement().amountEur()).isEqualByComparingTo(b.settlement().amountEur());
    }

    // ── Tests 4, 5, 6: expectedHours y skip ──────────────────────────────────

    @Test
    void liquidaSoloDesdeElInicioDelContrato() {
        var useCase = new SettleContractUseCase(repo, publisher, new SyntheticProductionProfileGenerator(), calculator, CLOCK);
        var contract = new ContractForSettlement(
                CONTRATO_ID, EnergySource.SOLAR, SettlementType.VIRTUAL,
                new BigDecimal("50"), new BigDecimal("10.00"),
                LocalDate.of(2026, 11, 15), null);
        var period = YearMonth.of(2026, 11);
        var prices = preciosConstantes(horasDeDia(LocalDate.of(2026, 11, 20)), "40");

        var outcome = useCase.settle(contract, period, prices);

        var settled = (SettleOutcome.Settled) outcome;
        // 16 días (15/11 → 01/12) × 24 h, noviembre sin DST
        assertThat(settled.settlement().expectedHours()).isEqualTo(384);
    }

    @Test
    void saltaContratoConFechaFinAnteriorAlPeriodo() {
        var useCase = new SettleContractUseCase(repo, publisher, new SyntheticProductionProfileGenerator(), calculator, CLOCK);
        var contract = new ContractForSettlement(
                CONTRATO_ID, EnergySource.SOLAR, SettlementType.VIRTUAL,
                new BigDecimal("50"), new BigDecimal("10.00"),
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 10, 31));
        var period = YearMonth.of(2026, 11);
        var prices = preciosConstantes(horasDeDia(LocalDate.of(2026, 11, 10)), "40");

        var outcome = useCase.settle(contract, period, prices);

        assertThat(outcome).isInstanceOf(SettleOutcome.Skipped.class);
        var skipped = (SettleOutcome.Skipped) outcome;
        assertThat(skipped.reason()).isEqualTo("contrato no activo en el período");
        assertThat(repo.saved).isEmpty();
    }

    @Test
    void expectedHoursParaOctubreCompletoConDST() {
        var useCase = new SettleContractUseCase(repo, publisher, new SyntheticProductionProfileGenerator(), calculator, CLOCK);
        var contract = new ContractForSettlement(
                CONTRATO_ID, EnergySource.SOLAR, SettlementType.VIRTUAL,
                new BigDecimal("50"), new BigDecimal("10.00"),
                LocalDate.of(2026, 1, 1), null);
        var period = YearMonth.of(2026, 10);
        var prices = preciosConstantes(horasDeDia(LocalDate.of(2026, 10, 10)), "40");

        var outcome = useCase.settle(contract, period, prices);

        var settled = (SettleOutcome.Settled) outcome;
        // Octubre 2026 en Europe/Madrid: 31 × 24 + 1 hora extra por fin de DST = 745
        assertThat(settled.settlement().expectedHours()).isEqualTo(745);
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private static ContractForSettlement contrato(SettlementType type, LocalDate start, LocalDate end) {
        return new ContractForSettlement(
                CONTRATO_ID, EnergySource.SOLAR, type,
                new BigDecimal("50"), new BigDecimal("10.00"),
                start, end);
    }

    /** 24 horas del día local de Madrid en el offset estándar (sin cambios de DST para 2026-11). */
    private static List<OffsetDateTime> horasDeDia(LocalDate day) {
        return IntStream.range(0, 24)
                .mapToObj(h -> day.atTime(h, 0).atZone(ZoneId.of("Europe/Madrid")).toOffsetDateTime())
                .toList();
    }

    private static List<SpotHourlyPrice> preciosConstantes(List<OffsetDateTime> hours, String eurMwh) {
        return hours.stream()
                .map(h -> new SpotHourlyPrice(h, new BigDecimal(eurMwh)))
                .toList();
    }

    /** Devuelve 1.00 MWh por cada hora, ignorando la tecnología y la capacidad. */
    private static final class FakeUnitProfileGenerator implements ProductionProfileGenerator {
        @Override
        public List<HourlyProduction> generate(EnergySource source, BigDecimal capacityMw,
                                               List<OffsetDateTime> hours, long seed) {
            return hours.stream()
                    .map(h -> new HourlyProduction(h, new BigDecimal("1.00")))
                    .toList();
        }
    }

    private static final class FakeSettlementRepository implements SettlementRepository {
        private final List<Settlement> saved = new ArrayList<>();

        @Override
        public Settlement save(Settlement s) {
            saved.add(s);
            return s;
        }

        @Override
        public PageResult<Settlement> findByContractId(UUID contractId, PageQuery query) {
            throw new UnsupportedOperationException("no se usa en estos tests");
        }
    }

    private static final class FakeSettlementEventPublisher implements SettlementEventPublisher {
        private final List<SettlementCalculated> events = new ArrayList<>();

        @Override
        public void publish(SettlementCalculated event) {
            events.add(event);
        }
    }
}
