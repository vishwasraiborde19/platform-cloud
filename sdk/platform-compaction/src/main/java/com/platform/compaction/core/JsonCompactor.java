package com.platform.compaction.core;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Map;

/**
 * Compacts a JSON document: minifies it and optionally drops nulls / empty values and sorts keys.
 * Pure Java (Jackson only), thread-safe and stateless, so it can be used in-process by any service.
 */
public class JsonCompactor {

    private final ObjectMapper mapper;

    /** Uses a private default {@link ObjectMapper}. */
    public JsonCompactor() {
        this(JsonMapper.builderWithJackson2Defaults().build());
    }

    /** Reuse an application-wide mapper if you already have one. */
    public JsonCompactor(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public CompactionResult compact(String payload, CompactionOptions options) {
        if (payload == null || payload.isBlank()) {
            throw new InvalidPayloadException("Payload is empty", null);
        }
        JsonNode root;
        try (JsonParser parser = mapper.createParser(payload)) {
            root = mapper.readTree(parser);
            // readTree stops after the first value; reject trailing content explicitly.
            if (parser.nextToken() != null) {
                throw new InvalidPayloadException("Unexpected content after JSON value", null);
            }
        } catch (JacksonException e) {
            throw new InvalidPayloadException("Invalid JSON: " + e.getOriginalMessage(), e);
        }
        if (root == null || root.isMissingNode()) {
            throw new InvalidPayloadException("Payload is empty", null);
        }

        JsonNode cleaned = transform(root, options);
        String out = cleaned == null ? "null" : cleaned.toString(); // JsonNode.toString() is compact
        return new CompactionResult(out,
                payload.getBytes(StandardCharsets.UTF_8).length,
                out.getBytes(StandardCharsets.UTF_8).length);
    }

    /** Returns the transformed node, or null if it should be removed from its parent. */
    private JsonNode transform(JsonNode node, CompactionOptions o) {
        if (node.isObject()) {
            var entries = new ArrayList<Map.Entry<String, JsonNode>>();
            entries.addAll(node.properties());
            if (o.sortKeys()) {
                entries.sort(Map.Entry.comparingByKey());
            }
            ObjectNode obj = JsonNodeFactory.instance.objectNode();
            for (var e : entries) {
                JsonNode child = transform(e.getValue(), o);
                if (child != null) obj.set(e.getKey(), child);
            }
            return o.removeEmpty() && obj.isEmpty() ? null : obj;
        }
        if (node.isArray()) {
            ArrayNode arr = JsonNodeFactory.instance.arrayNode();
            for (JsonNode item : node) {
                // Array positions are meaningful: never drop elements, only compact them.
                JsonNode child = transform(item, o);
                arr.add(child == null ? JsonNodeFactory.instance.nullNode() : child);
            }
            return o.removeEmpty() && arr.isEmpty() ? null : arr;
        }
        if (node.isNull()) {
            return o.removeNulls() ? null : node;
        }
        if (node.isString() && o.removeEmpty() && node.asString("").isEmpty()) {
            return null;
        }
        return node;
    }
}
