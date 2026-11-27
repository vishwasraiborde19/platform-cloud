package com.platform.messaging.consumer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.messaging.Event;

/**
 * Turns the JSON text of a Kafka message into an {@link Event}. Use it inside a {@code @KafkaListener}:
 *
 * <pre>{@code
 * @KafkaListener(topics = "orders")
 * void on(String message) {
 *     Event<OrderPlaced> event = reader.read(message, OrderPlaced.class);
 * }
 * }</pre>
 */
public class EventReader {

    private final ObjectMapper mapper;

    public EventReader(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public <P> Event<P> read(String json, Class<P> payloadType) {
        if (json == null || json.isBlank()) {
            throw new EventFormatException("Message is empty", null);
        }
        JavaType type = mapper.getTypeFactory().constructParametricType(Event.class, payloadType);
        try {
            return mapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new EventFormatException("Not a valid event: " + e.getOriginalMessage(), e);
        }
    }

    /** Reads the envelope and leaves the payload as a JSON tree. */
    public Event<JsonNode> read(String json) {
        return read(json, JsonNode.class);
    }
}
