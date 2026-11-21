package com.fran.ppa.contracts.application;

import com.fran.ppa.contracts.domain.PpaContract;
import com.fran.ppa.shared.events.ContractUpdated;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class UpdateContractUseCase {

    private final ContractRepository repository;
    private final ContractEventPublisher publisher;
    private final Clock clock;

    public UpdateContractUseCase(ContractRepository repository,
                                 ContractEventPublisher publisher,
                                 Clock clock) {
        this.repository = repository;
        this.publisher = publisher;
        this.clock = clock;
    }

    @Transactional
    public PpaContract update(UUID id, UpdateContractCommand cmd) {
        repository.findById(id).orElseThrow(() -> new ContractNotFoundException(id));
        var updated = new PpaContract(
                id,
                cmd.counterparty(),
                cmd.type(),
                cmd.technology(),
                cmd.fixedPriceEurMwh(),
                cmd.capacityMw(),
                cmd.startDate(),
                cmd.endDate());
        var saved = repository.save(updated);
        publisher.publish(new ContractUpdated(
                UUID.randomUUID(), "ContractUpdated", 1,
                OffsetDateTime.now(clock),
                saved.id(), saved.counterparty(),
                saved.type().name(), saved.technology().name(),
                saved.fixedPriceEurMwh(), saved.capacityMw(),
                saved.startDate(), saved.endDate()));
        return saved;
    }
}
