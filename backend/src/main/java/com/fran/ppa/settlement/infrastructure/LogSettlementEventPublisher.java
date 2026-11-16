package com.fran.ppa.settlement.infrastructure;

import com.fran.ppa.settlement.application.SettlementEventPublisher;
import com.fran.ppa.shared.events.SettlementCalculated;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class LogSettlementEventPublisher implements SettlementEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(LogSettlementEventPublisher.class);

    @Override
    public void publish(SettlementCalculated event) {
        log.info("SettlementCalculated eventId={} contractId={} period={} amountEur={}",
                event.eventId(), event.contractId(), event.period(), event.amountEur());
    }
}
