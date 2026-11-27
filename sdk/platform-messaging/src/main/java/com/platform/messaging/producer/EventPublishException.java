package com.platform.messaging.producer;

/** The event could not be serialised, or the broker did not accept it. */
public class EventPublishException extends RuntimeException {

    public EventPublishException(String message, Throwable cause) {
        super(message, cause);
    }
}
