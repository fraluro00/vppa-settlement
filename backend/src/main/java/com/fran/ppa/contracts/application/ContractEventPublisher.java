package com.fran.ppa.contracts.application;

import com.fran.ppa.shared.events.ContractCreated;
import com.fran.ppa.shared.events.ContractUpdated;

public interface ContractEventPublisher {

    void publish(ContractCreated event);

    void publish(ContractUpdated event);
}
