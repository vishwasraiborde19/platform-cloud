package com.platform.messaging;

import java.util.Map;

/**
 * @param source               the service that produced the event
 * @param eventId              unique id, for de-duplication and tracing
 * @param eventVersion         version of the payload contract
 * @param additionalProperties free-form extra headers (never null)
 */
public record EventHeader(String source, String eventId, String eventVersion, Map<String, String> additionalProperties) {

    public EventHeader {
        additionalProperties = additionalProperties == null ? Map.of() : Map.copyOf(additionalProperties);
    }
}
