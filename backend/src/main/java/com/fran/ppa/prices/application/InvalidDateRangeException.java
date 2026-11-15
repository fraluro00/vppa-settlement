package com.fran.ppa.prices.application;

import com.fran.ppa.shared.error.InvalidRequestException;

public class InvalidDateRangeException extends InvalidRequestException {

    public InvalidDateRangeException(String message) {
        super(message);
    }
}
