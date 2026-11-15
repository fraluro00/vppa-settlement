package com.fran.ppa.prices.infrastructure;

import com.fran.ppa.prices.application.PriceEventPublisher;
import com.fran.ppa.shared.events.PriceIngested;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class LogPriceEventPublisher implements PriceEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(LogPriceEventPublisher.class);

    @Override
    public void publish(PriceIngested event) {
        log.info("PriceIngested eventId={} date={} prices={}",
                event.eventId(), event.date(), event.prices().size());
    }
}
