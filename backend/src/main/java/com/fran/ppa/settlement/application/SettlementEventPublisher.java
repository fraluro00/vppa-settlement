package com.fran.ppa.settlement.application;

import com.fran.ppa.shared.events.SettlementCalculated;

public interface SettlementEventPublisher {

    void publish(SettlementCalculated event);
}
