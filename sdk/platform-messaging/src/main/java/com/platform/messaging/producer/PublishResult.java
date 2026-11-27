package com.platform.messaging.producer;

/** Where the broker stored a published event. */
public record PublishResult(String topic, int partition, long offset) {
}
