package com.platform.messaging;

import java.time.Instant;
import java.util.UUID;

/**
 * The envelope every platform event travels in. {@code eventTime} is an ISO-8601 instant.
 *
 * @param <P> the payload type
 */
public record Event<P>(EventHeader header, String eventName, String eventType, String eventTime, P payload) {

    /** A new event with a fresh id and the current time. */
    public static <P> Event<P> of(String source, String eventName, String eventType, P payload) {
        return new Event<>(
                new EventHeader(source, UUID.randomUUID().toString(), "1", null),
                eventName, eventType, Instant.now().toString(), payload);
    }
}
