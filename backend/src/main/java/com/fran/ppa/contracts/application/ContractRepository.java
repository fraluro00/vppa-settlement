package com.fran.ppa.contracts.application;

import com.fran.ppa.contracts.domain.PpaContract;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import java.util.Optional;
import java.util.UUID;

public interface ContractRepository {

    PpaContract save(PpaContract contract);

    Optional<PpaContract> findById(UUID id);

    PageResult<PpaContract> findAll(PageQuery query);
}
