package com.fran.ppa.notifications.application;

import com.fran.ppa.notifications.domain.PriceAlert;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class CreateAlertUseCase {

    private final AlertRepository repository;

    public CreateAlertUseCase(AlertRepository repository) {
        this.repository = repository;
    }

    public PriceAlert create(CreateAlertCommand cmd) {
        var alert = new PriceAlert(
                UUID.randomUUID(),
                cmd.owner(),
                cmd.thresholdEurMwh(),
                cmd.direction(),
                true);
        return repository.save(alert);
    }
}
