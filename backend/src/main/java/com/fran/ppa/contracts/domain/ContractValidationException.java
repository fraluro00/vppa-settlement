package com.fran.ppa.contracts.domain;

import com.fran.ppa.shared.error.InvalidRequestException;

public class ContractValidationException extends InvalidRequestException {

    public ContractValidationException(String message) {
        super(message);
    }
}
