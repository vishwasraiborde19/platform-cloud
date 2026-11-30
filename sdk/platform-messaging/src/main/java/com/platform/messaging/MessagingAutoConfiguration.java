package com.platform.messaging;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import com.platform.messaging.consumer.EventFormatException;
import com.platform.messaging.consumer.EventReader;
import com.platform.messaging.producer.EventPublisher;
import com.platform.messaging.producer.KafkaEventPublisher;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Wires the messaging SDK on top of Spring Boot's Kafka support: connection settings stay in
 * {@code spring.kafka.*}; this adds the {@link EventPublisher}, the {@link EventReader} and a retry + dead-letter
 * error handler that Spring Boot applies to every {@code @KafkaListener}.
 */
@AutoConfiguration(after = {KafkaAutoConfiguration.class, JacksonAutoConfiguration.class})
@ConditionalOnClass(KafkaTemplate.class)
@EnableConfigurationProperties(MessagingProperties.class)
public class MessagingAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    EventReader eventReader(ObjectProvider<ObjectMapper> mapper) {
        return new EventReader(mapper.getIfAvailable(() -> JsonMapper.builderWithJackson2Defaults().build()));
    }

    @Bean
    @ConditionalOnBean(KafkaTemplate.class)
    @ConditionalOnMissingBean(EventPublisher.class)
    EventPublisher eventPublisher(KafkaTemplate<String, String> template, ObjectProvider<ObjectMapper> mapper) {
        return new KafkaEventPublisher(template, mapper.getIfAvailable(() -> JsonMapper.builderWithJackson2Defaults().build()));
    }

    @Bean
    @ConditionalOnMissingBean(CommonErrorHandler.class)
    @SuppressWarnings("unchecked")
    CommonErrorHandler consumerErrorHandler(MessagingProperties props,
                                            ObjectProvider<KafkaTemplate<?, ?>> templates) {
        long retries = Math.max(0, props.getMaxAttempts() - 1L);
        FixedBackOff backOff = new FixedBackOff(props.getBackoff().toMillis(), retries);
        KafkaTemplate<?, ?> template = templates.getIfAvailable();
        DefaultErrorHandler handler;
        if (props.isDeadLetterEnabled() && template != null) {
            String suffix = props.getDeadLetterSuffix();
            DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                    (KafkaOperations<Object, Object>) template,
                    (record, exception) -> new TopicPartition(record.topic() + suffix, -1));
            handler = new DefaultErrorHandler(recoverer, backOff);
        } else {
            handler = new DefaultErrorHandler(backOff);
        }
        // A malformed message will not get better by trying again.
        handler.addNotRetryableExceptions(EventFormatException.class);
        return handler;
    }
}
