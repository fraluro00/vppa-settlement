package com.fran.ppa.prices.domain;

public class PriceSourceUnavailableException extends RuntimeException {

    public PriceSourceUnavailableException(String message) {
        super(message);
    }

    public PriceSourceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
