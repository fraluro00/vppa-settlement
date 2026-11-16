package com.fran.ppa.settlement.infrastructure;

import com.fran.ppa.settlement.application.ListSettlementsUseCase;
import com.fran.ppa.settlement.application.NoSettlementPricesException;
import com.fran.ppa.settlement.application.RunSettlementUseCase;
import com.fran.ppa.settlement.application.RunSettlementUseCase.RunResult;
import com.fran.ppa.settlement.domain.Settlement;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import com.fran.ppa.shared.error.InvalidRequestException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/settlements")
@Tag(name = "Settlements")
public class SettlementController {

    private final RunSettlementUseCase runUseCase;
    private final ListSettlementsUseCase listUseCase;

    public SettlementController(RunSettlementUseCase runUseCase, ListSettlementsUseCase listUseCase) {
        this.runUseCase = runUseCase;
        this.listUseCase = listUseCase;
    }

    @GetMapping
    @Operation(summary = "Lista liquidaciones de un contrato (paginadas, period desc)")
    public SettlementPageResponse list(
            @RequestParam UUID contractId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var result = listUseCase.list(contractId, new PageQuery(page, size));
        return toPageResponse(result);
    }

    @PostMapping("/run")
    @Operation(summary = "Liquida todos los contratos para un período YYYY-MM")
    public RunResponse run(@RequestParam String period) {
        YearMonth ym;
        try {
            ym = YearMonth.parse(period);
        } catch (DateTimeParseException e) {
            throw new InvalidRequestException("Período inválido; use formato YYYY-MM");
        }
        var result = runUseCase.run(ym);
        return toRunResponse(result);
    }

    private static SettlementPageResponse toPageResponse(PageResult<Settlement> r) {
        return new SettlementPageResponse(
                r.content().stream().map(SettlementController::toResponse).toList(),
                r.page(), r.size(), r.totalElements(), r.totalPages());
    }

    private static SettlementResponse toResponse(Settlement s) {
        return new SettlementResponse(s.id(), s.contractId(), s.period().toString(),
                s.amountEur(), s.totalEnergyMwh(), s.hoursSettled(), s.expectedHours(), s.complete());
    }

    private static RunResponse toRunResponse(RunResult r) {
        var settled = r.settled().stream()
                .map(s -> new RunResponse.SettledItem(s.contractId(), s.amountEur(),
                        s.totalEnergyMwh(), s.hoursSettled(), s.expectedHours(), s.complete()))
                .toList();
        var skipped = r.skipped().stream()
                .map(sk -> new RunResponse.SkippedItem(sk.contractId(), sk.reason()))
                .toList();
        return new RunResponse(r.period().toString(), settled, skipped);
    }

    record SettlementResponse(UUID id, UUID contractId, String period,
            BigDecimal amountEur, BigDecimal totalEnergyMwh,
            int hoursSettled, int expectedHours, boolean complete) {}

    record SettlementPageResponse(List<SettlementResponse> content,
            int page, int size, long totalElements, int totalPages) {}

    record RunResponse(String period, List<SettledItem> settled, List<SkippedItem> skipped) {
        record SettledItem(UUID contractId, BigDecimal amountEur, BigDecimal totalEnergyMwh,
                int hoursSettled, int expectedHours, boolean complete) {}
        record SkippedItem(UUID contractId, String reason) {}
    }
}
