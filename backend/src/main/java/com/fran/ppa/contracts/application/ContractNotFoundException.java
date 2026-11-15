package com.fran.ppa.contracts.application;

import com.fran.ppa.shared.error.ResourceNotFoundException;
import java.util.UUID;

public class ContractNotFoundException extends ResourceNotFoundException {

    public ContractNotFoundException(UUID id) {
        super("Contrato no encontrado: " + id);
    }
}
