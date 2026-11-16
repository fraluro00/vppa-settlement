package com.fran.ppa.notifications.application;

import com.fran.ppa.shared.error.ResourceNotFoundException;
import java.util.UUID;

public class AlertNotFoundException extends ResourceNotFoundException {

    public AlertNotFoundException(UUID id) {
        super("Alerta no encontrada: " + id);
    }
}
