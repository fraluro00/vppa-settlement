package com.fran.ppa.settlement.application;

import com.fran.ppa.settlement.domain.Settlement;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class ListSettlementsUseCase {

    private final SettlementRepository repository;

    public ListSettlementsUseCase(SettlementRepository repository) {
        this.repository = repository;
    }

    public PageResult<Settlement> list(UUID contractId, PageQuery query) {
        return repository.findByContractId(contractId, query);
    }
}
