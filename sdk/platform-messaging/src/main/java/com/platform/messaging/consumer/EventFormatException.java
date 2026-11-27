package com.platform.messaging.consumer;

/** A received message is not a valid event envelope. Retrying cannot fix it, so the consumer error handler skips retries. */
public class EventFormatException extends RuntimeException {

    public EventFormatException(String message, Throwable cause) {
        super(message, cause);
    }
}
