package com.platform.messaging.producer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.messaging.Event;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Publishes events through a {@link KafkaTemplate}. The record value is the JSON envelope; {@code event-id},
 * {@code event-name} and {@code event-type} are also copied to Kafka headers so consumers can filter without parsing.
 *
 * <p>Note: the Kafka producer itself may block in {@code send} while it fetches topic metadata, for up to
 * {@code max.block.ms} (60 s by default). Lower it with {@code spring.kafka.producer.properties.max.block.ms} if callers
 * must fail fast. Failures are always reported through the returned future.
 */
public class KafkaEventPublisher implements EventPublisher {

    private final KafkaTemplate<String, String> template;
    private final ObjectMapper mapper;

    public KafkaEventPublisher(KafkaTemplate<String, String> template, ObjectMapper mapper) {
        this.template = template;
        this.mapper = mapper;
    }

    @Override
    public CompletableFuture<PublishResult> publish(String topic, String key, Event<?> event) {
        ProducerRecord<String, String> record = new ProducerRecord<>(topic, null, key, serialise(event));
        if (event.header() != null && event.header().eventId() != null) {
            addHeader(record, "event-id", event.header().eventId());
        }
        addHeader(record, "event-name", event.eventName());
        addHeader(record, "event-type", event.eventType());
        CompletableFuture<SendResult<String, String>> sent;
        try {
            sent = template.send(record);
        } catch (RuntimeException e) {
            // KafkaTemplate throws (after max.block.ms) when the broker or topic metadata is unavailable.
            return CompletableFuture.failedFuture(new EventPublishException("Could not send to " + topic, e));
        }
        return sent.thenApply(result -> new PublishResult(
                result.getRecordMetadata().topic(),
                result.getRecordMetadata().partition(),
                result.getRecordMetadata().offset()));
    }

    @Override
    public PublishResult publishAndWait(String topic, String key, Event<?> event, Duration timeout) {
        try {
            return publish(topic, key, event).get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new EventPublishException("Interrupted while publishing to " + topic, e);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof EventPublishException failure) {
                throw failure;
            }
            throw new EventPublishException("Broker rejected the event for " + topic, e.getCause());
        } catch (TimeoutException e) {
            throw new EventPublishException("Timed out publishing to " + topic, e);
        }
    }

    private String serialise(Event<?> event) {
        try {
            return mapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new EventPublishException("Event cannot be serialised: " + e.getOriginalMessage(), e);
        }
    }

    private static void addHeader(ProducerRecord<String, String> record, String name, String value) {
        if (value != null) {
            record.headers().add(new RecordHeader(name, value.getBytes(StandardCharsets.UTF_8)));
        }
    }
}
