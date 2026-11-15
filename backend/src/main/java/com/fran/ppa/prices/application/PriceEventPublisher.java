package com.fran.ppa.prices.application;

import com.fran.ppa.shared.events.PriceIngested;

public interface PriceEventPublisher {

    void publish(PriceIngested event);
}
