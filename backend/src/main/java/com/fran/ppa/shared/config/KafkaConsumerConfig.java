package com.fran.ppa.shared.config;

import com.fran.ppa.shared.error.ConflictException;
import com.fran.ppa.shared.error.InvalidRequestException;
import com.fran.ppa.shared.events.PriceIngested;
import com.fran.ppa.shared.events.SettlementCalculated;
import com.fran.ppa.shared.events.Topics;
import java.util.HashMap;
import java.util.Map;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.kafka.support.serializer.DelegatingByTypeSerializer;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.kafka.support.serializer.JacksonJsonDeserializer;
import org.springframework.kafka.support.serializer.JacksonJsonSerializer;
import tools.jackson.databind.json.JsonMapper;

@Configuration
class KafkaConsumerConfig {

    private static final Logger log = LoggerFactory.getLogger(KafkaConsumerConfig.class);

    @Bean
    KafkaTemplate<String, Object> dltKafkaTemplate(
            KafkaProperties props, KafkaConnectionDetails connectionDetails, JsonMapper jsonMapper) {
        var cfg = new HashMap<>(props.buildProducerProperties());
        cfg.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG,
                String.join(",", connectionDetails.getBootstrapServers()));
        var jsonSer = new JacksonJsonSerializer<Object>(jsonMapper);
        jsonSer.setAddTypeInfo(false);
        var valueSer = new DelegatingByTypeSerializer(Map.of(
                byte[].class, new ByteArraySerializer(),
                Object.class, jsonSer
        ), true);
        return new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(cfg, new StringSerializer(), valueSer));
    }

    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, Object> dltKafkaTemplate) {
        var recoverer = new DeadLetterPublishingRecoverer(dltKafkaTemplate,
                (record, ex) -> new TopicPartition(Topics.DEAD_LETTER, -1)) {
            @Override
            public void accept(ConsumerRecord<?, ?> record, Consumer<?, ?> consumer, Exception exception) {
                log.warn("[DLT] topic={} partition={} offset={} error={}",
                        record.topic(), record.partition(), record.offset(),
                        exception.getClass().getSimpleName());
                super.accept(record, consumer, exception);
            }
        };
        var backOff = new ExponentialBackOffWithMaxRetries(3);
        backOff.setInitialInterval(1_000);
        backOff.setMultiplier(2.0);
        var handler = new DefaultErrorHandler(recoverer, backOff);
        handler.addNotRetryableExceptions(
                DeserializationException.class,
                InvalidRequestException.class,
                ConflictException.class);
        return handler;
    }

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
            ConsumerFactory<String, PriceIngested> priceIngestedConsumerFactory,
            DefaultErrorHandler kafkaErrorHandler) {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, PriceIngested>();
        factory.setConsumerFactory(priceIngestedConsumerFactory);
        factory.setCommonErrorHandler(kafkaErrorHandler);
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
            ConsumerFactory<String, SettlementCalculated> settlementCalculatedConsumerFactory,
            DefaultErrorHandler kafkaErrorHandler) {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, SettlementCalculated>();
        factory.setConsumerFactory(settlementCalculatedConsumerFactory);
        factory.setCommonErrorHandler(kafkaErrorHandler);
        return factory;
    }
}
