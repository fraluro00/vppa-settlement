package com.fran.ppa.contracts.application;

import com.fran.ppa.contracts.domain.PpaContract;
import com.fran.ppa.shared.events.ContractCreated;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class CreateContractUseCase {

    private final ContractRepository repository;
    private final ContractEventPublisher publisher;
    private final Clock clock;

    public CreateContractUseCase(ContractRepository repository,
                                 ContractEventPublisher publisher,
                                 Clock clock) {
        this.repository = repository;
        this.publisher = publisher;
        this.clock = clock;
    }

    @Transactional
    public PpaContract create(CreateContractCommand cmd) {
        var contract = new PpaContract(
                UUID.randomUUID(),
                cmd.counterparty(),
                cmd.type(),
                cmd.technology(),
                cmd.fixedPriceEurMwh(),
                cmd.capacityMw(),
                cmd.startDate(),
                cmd.endDate());
        var saved = repository.save(contract);
        publisher.publish(new ContractCreated(
                UUID.randomUUID(), "ContractCreated", 1,
                OffsetDateTime.now(clock),
                saved.id(), saved.counterparty(),
                saved.type().name(), saved.technology().name(),
                saved.fixedPriceEurMwh(), saved.capacityMw(),
                saved.startDate(), saved.endDate()));
        return saved;
    }
}
