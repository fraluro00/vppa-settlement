package com.fran.ppa.shared.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ClockConfig {

    @Bean
    Clock systemClock() {
        return Clock.system(ZoneId.of("Europe/Madrid"));
    }
}
