package com.platform.messaging.producer;

import com.platform.messaging.Event;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;

/** Publishes {@link Event}s as JSON. */
public interface EventPublisher {

    /** Sends without waiting; the future completes when the broker has acknowledged the event. */
    CompletableFuture<PublishResult> publish(String topic, String key, Event<?> event);

    /** Sends and waits up to {@code timeout}; throws {@link EventPublishException} on failure or timeout. */
    PublishResult publishAndWait(String topic, String key, Event<?> event, Duration timeout);
}
