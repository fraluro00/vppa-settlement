package com.fran.ppa.notifications.infrastructure;

import com.fran.ppa.notifications.domain.AlertEvaluator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class NotificationsConfig {

    @Bean
    AlertEvaluator alertEvaluator() {
        return new AlertEvaluator();
    }
}
