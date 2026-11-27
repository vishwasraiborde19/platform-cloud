package com.platform.compaction.core;

public record CompactionResult(String json, int originalBytes, int compactedBytes) {
    public int savedBytes() {
        return originalBytes - compactedBytes;
    }
}
