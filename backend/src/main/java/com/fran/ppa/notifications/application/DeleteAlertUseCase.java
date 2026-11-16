package com.fran.ppa.notifications.application;

import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class DeleteAlertUseCase {

    private final AlertRepository repository;

    public DeleteAlertUseCase(AlertRepository repository) {
        this.repository = repository;
    }

    public void delete(UUID id, String owner) {
        var alert = repository.findById(id).orElseThrow(() -> new AlertNotFoundException(id));
        if (!alert.owner().equals(owner)) {
            throw new AlertNotFoundException(id);
        }
        repository.deleteById(id);
    }
}
