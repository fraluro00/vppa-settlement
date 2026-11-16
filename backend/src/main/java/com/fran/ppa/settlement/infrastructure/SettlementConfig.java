package com.fran.ppa.settlement.infrastructure;

import com.fran.ppa.settlement.domain.ProductionProfileGenerator;
import com.fran.ppa.settlement.domain.SettlementCalculator;
import com.fran.ppa.settlement.domain.SyntheticProductionProfileGenerator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SettlementConfig {

    @Bean
    ProductionProfileGenerator productionProfileGenerator() {
        return new SyntheticProductionProfileGenerator();
    }

    @Bean
    SettlementCalculator settlementCalculator() {
        return new SettlementCalculator();
    }
}
