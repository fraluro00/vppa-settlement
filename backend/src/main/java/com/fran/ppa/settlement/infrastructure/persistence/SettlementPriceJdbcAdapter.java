package com.fran.ppa.settlement.infrastructure.persistence;

import com.fran.ppa.settlement.application.SettlementPricePort;
import com.fran.ppa.settlement.domain.SpotHourlyPrice;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class SettlementPriceJdbcAdapter implements SettlementPricePort {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    private final JdbcTemplate jdbc;

    public SettlementPriceJdbcAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<SpotHourlyPrice> findByPeriod(YearMonth period) {
        OffsetDateTime from = period.atDay(1).atStartOfDay(MADRID).toOffsetDateTime();
        OffsetDateTime to = period.plusMonths(1).atDay(1).atStartOfDay(MADRID).toOffsetDateTime();
        return jdbc.query(
                "SELECT hour, price_eur_mwh FROM hourly_price WHERE hour >= ? AND hour < ? ORDER BY hour",
                (rs, row) -> new SpotHourlyPrice(
                        rs.getObject("hour", OffsetDateTime.class),
                        rs.getBigDecimal("price_eur_mwh")),
                from, to);
    }
}
