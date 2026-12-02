package com.fran.ppa.contracts.infrastructure;

import com.fran.ppa.contracts.application.CreateContractCommand;
import com.fran.ppa.contracts.application.CreateContractUseCase;
import com.fran.ppa.contracts.application.GetContractUseCase;
import com.fran.ppa.contracts.application.ListContractsUseCase;
import com.fran.ppa.contracts.application.UpdateContractCommand;
import com.fran.ppa.contracts.application.UpdateContractUseCase;
import com.fran.ppa.contracts.domain.PpaContract;
import com.fran.ppa.contracts.domain.PpaType;
import com.fran.ppa.contracts.domain.Technology;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/contracts")
@Tag(name = "Contracts")
public class ContractController {

    private final CreateContractUseCase createUseCase;
    private final GetContractUseCase getUseCase;
    private final ListContractsUseCase listUseCase;
    private final UpdateContractUseCase updateUseCase;

    public ContractController(CreateContractUseCase createUseCase,
                              GetContractUseCase getUseCase,
                              ListContractsUseCase listUseCase,
                              UpdateContractUseCase updateUseCase) {
        this.createUseCase = createUseCase;
        this.getUseCase = getUseCase;
        this.listUseCase = listUseCase;
        this.updateUseCase = updateUseCase;
    }

    @PostMapping
    @Operation(summary = "Crea un contrato PPA")
    public ResponseEntity<ContractResponse> create(@Valid @RequestBody CreateContractRequest req) {
        var contract = createUseCase.create(new CreateContractCommand(
                req.counterparty(), req.type(), req.technology(),
                req.fixedPriceEurMwh(), req.capacityMw(), req.startDate(), req.endDate()));
        return ResponseEntity
                .created(URI.create("/api/v1/contracts/" + contract.id()))
                .body(toResponse(contract));
    }

    @GetMapping
    @Operation(summary = "Lista contratos paginados (máx. size=100, orden: created_at desc)")
    public ContractPageResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var result = listUseCase.list(new PageQuery(page, size));
        return toPageResponse(result);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulta un contrato por ID")
    public ContractResponse get(@PathVariable UUID id) {
        return toResponse(getUseCase.get(id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Actualiza un contrato PPA")
    public ContractResponse update(@PathVariable UUID id,
                                   @Valid @RequestBody UpdateContractRequest req) {
        var contract = updateUseCase.update(id, new UpdateContractCommand(
                req.counterparty(), req.type(), req.technology(),
                req.fixedPriceEurMwh(), req.capacityMw(), req.startDate(), req.endDate()));
        return toResponse(contract);
    }

    private static ContractResponse toResponse(PpaContract c) {
        return new ContractResponse(c.id(), c.counterparty(), c.type(), c.technology(),
                c.fixedPriceEurMwh(), c.capacityMw(), c.startDate(), c.endDate());
    }

    private static ContractPageResponse toPageResponse(PageResult<PpaContract> r) {
        return new ContractPageResponse(
                r.content().stream().map(ContractController::toResponse).toList(),
                r.page(), r.size(), r.totalElements(), r.totalPages());
    }

    /** Longitud de la columna contracts.counterparty (VARCHAR(120)): más allá fallaría en la base con un 500. */
    static final int COUNTERPARTY_MAX = 120;

    record CreateContractRequest(
            @NotBlank @Size(max = COUNTERPARTY_MAX, message = "no puede superar {max} caracteres") String counterparty,
            @NotNull PpaType type,
            @NotNull Technology technology,
            @NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal fixedPriceEurMwh,
            @NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal capacityMw,
            @NotNull LocalDate startDate,
            LocalDate endDate) {}

    record UpdateContractRequest(
            @NotBlank @Size(max = COUNTERPARTY_MAX, message = "no puede superar {max} caracteres") String counterparty,
            @NotNull PpaType type,
            @NotNull Technology technology,
            @NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal fixedPriceEurMwh,
            @NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal capacityMw,
            @NotNull LocalDate startDate,
            LocalDate endDate) {}

    record ContractResponse(
            UUID id, String counterparty, PpaType type, Technology technology,
            BigDecimal fixedPriceEurMwh, BigDecimal capacityMw,
            LocalDate startDate, LocalDate endDate) {}

    record ContractPageResponse(
            List<ContractResponse> content,
            int page, int size, long totalElements, int totalPages) {}
}
