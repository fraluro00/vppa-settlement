package com.fran.ppa.contracts.application;

import com.fran.ppa.contracts.domain.PpaContract;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import org.springframework.stereotype.Component;

@Component
public class ListContractsUseCase {

    private final ContractRepository repository;

    public ListContractsUseCase(ContractRepository repository) {
        this.repository = repository;
    }

    public PageResult<PpaContract> list(PageQuery query) {
        return repository.findAll(query);
    }
}
