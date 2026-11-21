package com.fran.ppa.shared.config;

import com.fran.ppa.shared.events.PriceIngested;
import com.fran.ppa.shared.events.SettlementCalculated;
import java.util.HashMap;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.kafka.support.serializer.JacksonJsonDeserializer;
import tools.jackson.databind.json.JsonMapper;

@Configuration
class KafkaConsumerConfig {

    @Bean
    ConsumerFactory<String, PriceIngested> priceIngestedConsumerFactory(
            KafkaProperties props, KafkaConnectionDetails connectionDetails, JsonMapper jsonMapper) {
        var cfg = new HashMap<>(props.buildConsumerProperties());
        cfg.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                String.join(",", connectionDetails.getBootstrapServers()));
        var innerDeser = new JacksonJsonDeserializer<>(PriceIngested.class, jsonMapper);
        innerDeser.setUseTypeHeaders(false);
        return new DefaultKafkaConsumerFactory<>(cfg, new StringDeserializer(),
                new ErrorHandlingDeserializer<>(innerDeser));
    }

    @Bean
    ConcurrentKafkaListenerContainerFactory<String, PriceIngested> priceIngestedListenerContainerFactory(
            ConsumerFactory<String, PriceIngested> priceIngestedConsumerFactory) {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, PriceIngested>();
        factory.setConsumerFactory(priceIngestedConsumerFactory);
        return factory;
    }

    @Bean
    ConsumerFactory<String, SettlementCalculated> settlementCalculatedConsumerFactory(
            KafkaProperties props, KafkaConnectionDetails connectionDetails, JsonMapper jsonMapper) {
        var cfg = new HashMap<>(props.buildConsumerProperties());
        cfg.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                String.join(",", connectionDetails.getBootstrapServers()));
        var innerDeser = new JacksonJsonDeserializer<>(SettlementCalculated.class, jsonMapper);
        innerDeser.setUseTypeHeaders(false);
        return new DefaultKafkaConsumerFactory<>(cfg, new StringDeserializer(),
                new ErrorHandlingDeserializer<>(innerDeser));
    }

    @Bean
    ConcurrentKafkaListenerContainerFactory<String, SettlementCalculated>
    settlementCalculatedListenerContainerFactory(
            ConsumerFactory<String, SettlementCalculated> settlementCalculatedConsumerFactory) {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, SettlementCalculated>();
        factory.setConsumerFactory(settlementCalculatedConsumerFactory);
        return factory;
    }
}
