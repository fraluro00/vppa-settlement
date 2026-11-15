package com.fran.ppa.contracts.infrastructure.persistence;

import com.fran.ppa.contracts.application.ContractRepository;
import com.fran.ppa.contracts.domain.PpaContract;
import com.fran.ppa.contracts.domain.PpaType;
import com.fran.ppa.contracts.domain.Technology;
import com.fran.ppa.shared.PageQuery;
import com.fran.ppa.shared.PageResult;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

@Component
public class PpaContractJpaAdapter implements ContractRepository {

    private final PpaContractJpaRepository jpa;

    public PpaContractJpaAdapter(PpaContractJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public PpaContract save(PpaContract contract) {
        return toDomain(jpa.save(toEntity(contract)));
    }

    @Override
    public Optional<PpaContract> findById(UUID id) {
        return jpa.findById(id).map(PpaContractJpaAdapter::toDomain);
    }

    @Override
    public PageResult<PpaContract> findAll(PageQuery query) {
        var sort = Sort.by("createdAt").descending().and(Sort.by("id"));
        var pageable = PageRequest.of(query.page(), query.size(), sort);
        var page = jpa.findAll(pageable);
        var content = page.getContent().stream().map(PpaContractJpaAdapter::toDomain).toList();
        return new PageResult<>(content, page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }

    private static PpaContractEntity toEntity(PpaContract c) {
        return new PpaContractEntity(
                c.id(), c.counterparty(), c.type().name(), c.technology().name(),
                c.fixedPriceEurMwh(), c.capacityMw(), c.startDate(), c.endDate());
    }

    private static PpaContract toDomain(PpaContractEntity e) {
        return new PpaContract(
                e.getId(), e.getCounterparty(),
                PpaType.valueOf(e.getType()), Technology.valueOf(e.getTechnology()),
                e.getFixedPriceEurMwh(), e.getCapacityMw(),
                e.getStartDate(), e.getEndDate());
    }
}
