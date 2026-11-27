package com.platform.compaction;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.compaction.core.CompactionOptions;
import com.platform.compaction.core.InvalidPayloadException;
import com.platform.compaction.core.JsonCompactor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JsonCompactorTest {
    private final JsonCompactor c = new JsonCompactor(new ObjectMapper());

    @Test
    void minifiesWhitespace() {
        var r = c.compact("{ \"a\" : 1,\n  \"b\" : [ 1, 2 ,3 ], \"s\": \"x y\" }", CompactionOptions.MINIFY_ONLY);
        assertEquals("{\"a\":1,\"b\":[1,2,3],\"s\":\"x y\"}", r.json());
        assertEquals(r.originalBytes() - r.compactedBytes(), r.savedBytes());
    }

    @Test
    void removesNullsAndEmptiesRecursively() {
        var r = c.compact("{\"a\":null,\"b\":\"\",\"c\":{\"d\":null,\"e\":[]},\"f\":0,\"g\":false}",
                new CompactionOptions(true, true, false));
        assertEquals("{\"f\":0,\"g\":false}", r.json());
    }

    @Test
    void keepsArrayPositions() {
        var r = c.compact("[1,null,{\"a\":null}]", new CompactionOptions(true, true, false));
        assertEquals("[1,null,null]", r.json());
    }

    @Test
    void sortsKeys() {
        var r = c.compact("{\"b\":1,\"a\":{\"z\":1,\"y\":2}}", new CompactionOptions(false, false, true));
        assertEquals("{\"a\":{\"y\":2,\"z\":1},\"b\":1}", r.json());
    }

    @Test
    void rejectsInvalidJson() {
        assertThrows(InvalidPayloadException.class, () -> c.compact("{\"a\":", CompactionOptions.MINIFY_ONLY));
        assertThrows(InvalidPayloadException.class, () -> c.compact("{} {}", CompactionOptions.MINIFY_ONLY));
        assertThrows(InvalidPayloadException.class, () -> c.compact("  ", CompactionOptions.MINIFY_ONLY));
    }
}
