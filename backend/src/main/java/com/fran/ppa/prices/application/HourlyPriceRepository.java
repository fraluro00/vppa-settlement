package com.fran.ppa.prices.application;

import com.fran.ppa.prices.domain.HourlyPrice;
import java.time.OffsetDateTime;
import java.util.List;

public interface HourlyPriceRepository {

    void save(HourlyPrice price);

    void saveAll(List<HourlyPrice> prices);

    List<HourlyPrice> findInRange(OffsetDateTime fromInclusive, OffsetDateTime toExclusive);
}
