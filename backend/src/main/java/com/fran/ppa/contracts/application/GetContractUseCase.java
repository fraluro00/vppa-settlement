package com.fran.ppa.contracts.application;

import com.fran.ppa.contracts.domain.PpaContract;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class GetContractUseCase {

    private final ContractRepository repository;

    public GetContractUseCase(ContractRepository repository) {
        this.repository = repository;
    }

    public PpaContract get(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new ContractNotFoundException(id));
    }
}
