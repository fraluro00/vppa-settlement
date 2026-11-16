package com.fran.ppa.notifications.application;

import com.fran.ppa.notifications.domain.PriceAlert;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class GetAlertUseCase {

    private final AlertRepository repository;

    public GetAlertUseCase(AlertRepository repository) {
        this.repository = repository;
    }

    public PriceAlert get(UUID id, String owner) {
        var alert = repository.findById(id)
                .orElseThrow(() -> new AlertNotFoundException(id));
        if (!alert.owner().equals(owner)) {
            throw new AlertNotFoundException(id);
        }
        return alert;
    }
}
