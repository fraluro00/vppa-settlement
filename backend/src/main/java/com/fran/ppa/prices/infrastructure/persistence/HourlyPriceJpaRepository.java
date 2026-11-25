package com.fran.ppa.prices.infrastructure.persistence;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface HourlyPriceJpaRepository extends JpaRepository<HourlyPriceEntity, OffsetDateTime> {

    List<HourlyPriceEntity> findByHourGreaterThanEqualAndHourLessThanOrderByHourAsc(
            OffsetDateTime from, OffsetDateTime to);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            INSERT INTO hourly_price (hour, price_eur_mwh, source)
            VALUES (:hour, :price, 'REE')
            ON CONFLICT (hour) DO UPDATE
              SET price_eur_mwh = EXCLUDED.price_eur_mwh
            """, nativeQuery = true)
    void upsert(@Param("hour") OffsetDateTime hour, @Param("price") BigDecimal price);
}
