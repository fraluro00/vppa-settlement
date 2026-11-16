package com.fran.ppa.notifications.infrastructure;

import com.fran.ppa.notifications.application.CreateAlertCommand;
import com.fran.ppa.notifications.application.CreateAlertUseCase;
import com.fran.ppa.notifications.application.DeleteAlertUseCase;
import com.fran.ppa.notifications.application.GetAlertUseCase;
import com.fran.ppa.notifications.application.ListAlertsUseCase;
import com.fran.ppa.notifications.domain.AlertDirection;
import com.fran.ppa.notifications.domain.PriceAlert;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/v1/alerts")
@Tag(name = "Alerts")
public class AlertController {

    private final CreateAlertUseCase createUseCase;
    private final GetAlertUseCase getUseCase;
    private final ListAlertsUseCase listUseCase;
    private final DeleteAlertUseCase deleteUseCase;

    public AlertController(CreateAlertUseCase createUseCase,
                           GetAlertUseCase getUseCase,
                           ListAlertsUseCase listUseCase,
                           DeleteAlertUseCase deleteUseCase) {
        this.createUseCase = createUseCase;
        this.getUseCase = getUseCase;
        this.listUseCase = listUseCase;
        this.deleteUseCase = deleteUseCase;
    }

    @PostMapping
    @Operation(summary = "Crea una alerta de precio (owner = usuario del JWT desde T9)")
    public ResponseEntity<AlertResponse> create(@Valid @RequestBody CreateAlertRequest req) {
        // owner hardcodeado hasta T9
        var alert = createUseCase.create(new CreateAlertCommand("demo", req.thresholdEurMwh(), req.direction()));
        return ResponseEntity
                .created(URI.create("/api/v1/alerts/" + alert.id()))
                .body(toResponse(alert));
    }

    @GetMapping
    @Operation(summary = "Lista alertas paginadas (orden: created_at desc)")
    public AlertPageResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return toPageResponse(listUseCase.list(new PageQuery(page, size)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulta una alerta por ID")
    public AlertResponse get(@PathVariable UUID id) {
        return toResponse(getUseCase.get(id));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Elimina una alerta")
    public void delete(@PathVariable UUID id) {
        deleteUseCase.delete(id);
    }

    private static AlertResponse toResponse(PriceAlert a) {
        return new AlertResponse(a.id(), a.owner(), a.thresholdEurMwh(), a.direction(), a.active());
    }

    private static AlertPageResponse toPageResponse(PageResult<PriceAlert> r) {
        return new AlertPageResponse(
                r.content().stream().map(AlertController::toResponse).toList(),
                r.page(), r.size(), r.totalElements(), r.totalPages());
    }

    record CreateAlertRequest(
            @NotNull @Digits(integer = 8, fraction = 2) BigDecimal thresholdEurMwh,
            @NotNull AlertDirection direction) {}

    record AlertResponse(
            UUID id, String owner, BigDecimal thresholdEurMwh,
            AlertDirection direction, boolean active) {}

    record AlertPageResponse(
            List<AlertResponse> content,
            int page, int size, long totalElements, int totalPages) {}
}
