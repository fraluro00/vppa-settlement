package com.fran.ppa.notifications.domain;

import com.fran.ppa.shared.error.InvalidRequestException;

public class AlertValidationException extends InvalidRequestException {

    public AlertValidationException(String message) {
        super(message);
    }
}
