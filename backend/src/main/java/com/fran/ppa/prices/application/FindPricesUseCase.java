package com.fran.ppa.prices.application;

import com.fran.ppa.prices.domain.HourlyPrice;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class FindPricesUseCase {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    private final HourlyPriceRepository repository;

    public FindPricesUseCase(HourlyPriceRepository repository) {
        this.repository = repository;
    }

    public List<HourlyPrice> find(LocalDate from, LocalDate to) {
        if (to.isBefore(from)) {
            throw new InvalidDateRangeException("'to' no puede ser anterior a 'from'");
        }
        if (ChronoUnit.DAYS.between(from, to) > 30) {
            throw new InvalidDateRangeException("El rango no puede superar 31 días");
        }
        var start = from.atStartOfDay(MADRID).toOffsetDateTime();
        var end = to.plusDays(1).atStartOfDay(MADRID).toOffsetDateTime();
        return repository.findInRange(start, end);
    }
}
