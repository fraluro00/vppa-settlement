package com.fran.ppa.notifications.application;

import com.fran.ppa.notifications.domain.PriceAlert;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class CreateAlertUseCase {

    /** Cada ingesta evalúa todas las alertas activas: sin tope, un usuario podría hundirla creando millones. */
    static final int MAX_ALERTS_PER_OWNER = 50;

    private final AlertRepository repository;

    public CreateAlertUseCase(AlertRepository repository) {
        this.repository = repository;
    }

    /**
     * Sincronizado para que el tope sea exacto aunque lleguen muchas altas a la vez (contar y guardar no son
     * atómicos). Es suficiente con una sola instancia, como la demo; con varias habría que moverlo a la base.
     */
    public synchronized PriceAlert create(CreateAlertCommand cmd) {
        if (repository.countByOwner(cmd.owner()) >= MAX_ALERTS_PER_OWNER) {
            throw new TooManyAlertsException(MAX_ALERTS_PER_OWNER);
        }
        var alert = new PriceAlert(
                UUID.randomUUID(),
                cmd.owner(),
                cmd.thresholdEurMwh(),
                cmd.direction(),
                true);
        return repository.save(alert);
    }
}
