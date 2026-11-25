package com.fran.ppa.prices.infrastructure.persistence;

import com.fran.ppa.prices.application.HourlyPriceRepository;
import com.fran.ppa.prices.domain.HourlyPrice;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class HourlyPriceJpaAdapter implements HourlyPriceRepository {

    private final HourlyPriceJpaRepository jpa;

    public HourlyPriceJpaAdapter(HourlyPriceJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional
    public void save(HourlyPrice price) {
        jpa.upsert(price.hour(), price.priceEurMwh());
    }

    @Override
    @Transactional
    public void saveAll(List<HourlyPrice> prices) {
        prices.forEach(p -> jpa.upsert(p.hour(), p.priceEurMwh()));
    }

    @Override
    public List<HourlyPrice> findInRange(OffsetDateTime fromInclusive, OffsetDateTime toExclusive) {
        return jpa.findByHourGreaterThanEqualAndHourLessThanOrderByHourAsc(fromInclusive, toExclusive)
                .stream()
                .map(e -> new HourlyPrice(e.getHour(), e.getPriceEurMwh()))
                .toList();
    }
}
