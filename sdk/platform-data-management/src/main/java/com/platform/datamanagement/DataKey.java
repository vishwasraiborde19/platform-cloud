package com.platform.datamanagement;

/**
 * A data key for envelope encryption: encrypt big data locally with {@link #plaintext()}, discard it, and store
 * {@link #wrapped()} next to the data. Hand {@code wrapped} back to {@link DataProtection#decrypt} to get the key again.
 */
public record DataKey(String keyName, int keyVersion, byte[] plaintext, String wrapped) {
}
