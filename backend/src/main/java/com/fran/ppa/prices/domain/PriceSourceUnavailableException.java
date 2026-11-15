package com.fran.ppa.prices.domain;

import com.fran.ppa.shared.error.ExternalServiceUnavailableException;

public class PriceSourceUnavailableException extends ExternalServiceUnavailableException {

    public PriceSourceUnavailableException(String message) {
        super(message);
    }

    public PriceSourceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
