package com.platform.compaction.core;

/**
 * @param removeNulls drop object members whose value is null
 * @param removeEmpty drop empty strings, empty arrays and empty objects (after children are compacted)
 * @param sortKeys    emit object members in alphabetical order (stable output, better gzip ratio)
 */
public record CompactionOptions(boolean removeNulls, boolean removeEmpty, boolean sortKeys) {
    public static final CompactionOptions MINIFY_ONLY = new CompactionOptions(false, false, false);
}
