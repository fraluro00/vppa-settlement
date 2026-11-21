package com.fran.ppa.notifications.infrastructure;

import com.fran.ppa.notifications.application.CreateAlertCommand;
import com.fran.ppa.notifications.application.CreateAlertUseCase;
import com.fran.ppa.notifications.application.DeleteAlertUseCase;
import com.fran.ppa.notifications.application.GetAlertUseCase;
import com.fran.ppa.notifications.application.ListAlertNotificationsUseCase;
import com.fran.ppa.notifications.application.ListAlertsUseCase;
import com.fran.ppa.notifications.domain.AlertDirection;
import com.fran.ppa.notifications.domain.AlertNotification;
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
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/alerts")
@Tag(name = "Alerts")
public class AlertController {

    private final CreateAlertUseCase createUseCase;
    private final GetAlertUseCase getUseCase;
    private final ListAlertsUseCase listUseCase;
    private final DeleteAlertUseCase deleteUseCase;
    private final ListAlertNotificationsUseCase listNotificationsUseCase;

    public AlertController(CreateAlertUseCase createUseCase,
                           GetAlertUseCase getUseCase,
                           ListAlertsUseCase listUseCase,
                           DeleteAlertUseCase deleteUseCase,
                           ListAlertNotificationsUseCase listNotificationsUseCase) {
        this.createUseCase = createUseCase;
        this.getUseCase = getUseCase;
        this.listUseCase = listUseCase;
        this.deleteUseCase = deleteUseCase;
        this.listNotificationsUseCase = listNotificationsUseCase;
    }

    @PostMapping
    @Operation(summary = "Crea una alerta de precio (owner = usuario del JWT)")
    public ResponseEntity<AlertResponse> create(@Valid @RequestBody CreateAlertRequest req,
                                                Authentication auth) {
        var alert = createUseCase.create(new CreateAlertCommand(auth.getName(), req.thresholdEurMwh(), req.direction()));
        return ResponseEntity
                .created(URI.create("/api/v1/alerts/" + alert.id()))
                .body(toResponse(alert));
    }

    @GetMapping
    @Operation(summary = "Lista las alertas del usuario autenticado (orden: created_at desc)")
    public AlertPageResponse list(Authentication auth,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return toPageResponse(listUseCase.list(auth.getName(), new PageQuery(page, size)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulta una alerta del usuario autenticado por ID")
    public AlertResponse get(@PathVariable UUID id, Authentication auth) {
        return toResponse(getUseCase.get(id, auth.getName()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Elimina una alerta del usuario autenticado")
    public void delete(@PathVariable UUID id, Authentication auth) {
        deleteUseCase.delete(id, auth.getName());
    }

    @GetMapping("/notifications")
    @Operation(summary = "Lista de avisos del usuario autenticado")
    public AlertNotificationPageResponse listNotifications(
            Authentication auth,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var result = listNotificationsUseCase.list(auth.getName(), new PageQuery(page, size));
        var content = result.content().stream().map(AlertController::toNotificationResponse).toList();
        return new AlertNotificationPageResponse(content, result.page(), result.size(),
                result.totalElements(), result.totalPages());
    }

    private static AlertResponse toResponse(PriceAlert a) {
        return new AlertResponse(a.id(), a.owner(), a.thresholdEurMwh(), a.direction(), a.active());
    }

    private static AlertPageResponse toPageResponse(PageResult<PriceAlert> r) {
        return new AlertPageResponse(
                r.content().stream().map(AlertController::toResponse).toList(),
                r.page(), r.size(), r.totalElements(), r.totalPages());
    }

    private static AlertNotificationResponse toNotificationResponse(AlertNotification n) {
        return new AlertNotificationResponse(n.id(), n.alertId(), n.hour(), n.priceEurMwh(), n.direction());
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

    record AlertNotificationResponse(
            UUID id, UUID alertId, OffsetDateTime hour,
            BigDecimal priceEurMwh, AlertDirection direction) {}

    record AlertNotificationPageResponse(
            List<AlertNotificationResponse> content,
            int page, int size, long totalElements, int totalPages) {}
}
