package com.platform.compaction.web;

import com.platform.compaction.core.CompactionOptions;
import com.platform.compaction.core.CompactionResult;
import com.platform.compaction.core.InvalidPayloadException;
import com.platform.compaction.core.JsonCompactor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class CompactionController {

    private final JsonCompactor compactor;

    public CompactionController(JsonCompactor compactor) {
        this.compactor = compactor;
    }

    /**
     * Body: any JSON document (object, array or scalar). Response: the compacted JSON.
     * Size statistics are returned in X-Original-Bytes / X-Compacted-Bytes / X-Saved-Bytes headers.
     */
    @PostMapping(value = "/compact", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> compact(@RequestBody String payload,
                                          @RequestParam(defaultValue = "false") boolean removeNulls,
                                          @RequestParam(defaultValue = "false") boolean removeEmpty,
                                          @RequestParam(defaultValue = "false") boolean sortKeys) {
        CompactionResult r = compactor.compact(payload, new CompactionOptions(removeNulls, removeEmpty, sortKeys));
        return ResponseEntity.ok()
                .header("X-Original-Bytes", String.valueOf(r.originalBytes()))
                .header("X-Compacted-Bytes", String.valueOf(r.compactedBytes()))
                .header("X-Saved-Bytes", String.valueOf(r.savedBytes()))
                .body(r.json());
    }

    @ExceptionHandler(InvalidPayloadException.class)
    public ProblemDetail invalid(InvalidPayloadException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
