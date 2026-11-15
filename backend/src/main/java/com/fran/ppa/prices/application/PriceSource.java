package com.fran.ppa.prices.application;

import com.fran.ppa.prices.domain.HourlyPrice;
import java.time.LocalDate;
import java.util.List;

public interface PriceSource {

    List<HourlyPrice> fetchDayAheadPrices(LocalDate day);
}
