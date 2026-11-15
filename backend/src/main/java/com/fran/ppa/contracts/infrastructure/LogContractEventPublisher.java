package com.fran.ppa.contracts.infrastructure;

import com.fran.ppa.contracts.application.ContractEventPublisher;
import com.fran.ppa.shared.events.ContractCreated;
import com.fran.ppa.shared.events.ContractUpdated;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class LogContractEventPublisher implements ContractEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(LogContractEventPublisher.class);

    @Override
    public void publish(ContractCreated event) {
        log.info("ContractCreated eventId={} contractId={}", event.eventId(), event.contractId());
    }

    @Override
    public void publish(ContractUpdated event) {
        log.info("ContractUpdated eventId={} contractId={}", event.eventId(), event.contractId());
    }
}
