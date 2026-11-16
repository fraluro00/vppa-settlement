package com.fran.ppa.settlement.application;

import com.fran.ppa.settlement.domain.SpotHourlyPrice;
import java.time.YearMonth;
import java.util.List;

public interface SettlementPricePort {

    List<SpotHourlyPrice> findByPeriod(YearMonth period);
}
