package com.fran.ppa.prices.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "hourly_price")
class HourlyPriceEntity {

    @Id
    @Column(name = "hour")
    private OffsetDateTime hour;

    @Column(name = "price_eur_mwh", nullable = false)
    private BigDecimal priceEurMwh;

    @Column(name = "source", nullable = false)
    private String source = "REE";

    protected HourlyPriceEntity() {}

    HourlyPriceEntity(OffsetDateTime hour, BigDecimal priceEurMwh, String source) {
        this.hour = hour;
        this.priceEurMwh = priceEurMwh;
        this.source = source;
    }

    OffsetDateTime getHour() { return hour; }
    BigDecimal getPriceEurMwh() { return priceEurMwh; }
    String getSource() { return source; }
}
