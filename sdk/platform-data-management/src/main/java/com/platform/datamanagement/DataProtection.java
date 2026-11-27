package com.platform.datamanagement;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Encrypt and decrypt data with keys held by the platform KMS. Applications never see key material, except short-lived
 * data keys they ask for explicitly.
 *
 * <p>{@code context} is optional extra data that is authenticated but not stored. It must be supplied again to
 * decrypt, which binds a ciphertext to e.g. a tenant or record id.
 */
public interface DataProtection {

    /** Returns a self-describing ciphertext string that can be stored as is. */
    String encrypt(String key, byte[] plaintext, Map<String, String> context);

    byte[] decrypt(String ciphertext, Map<String, String> context);

    /** Moves a ciphertext onto the key's current version (after a rotation) without the plaintext leaving the KMS. */
    String reencrypt(String ciphertext, Map<String, String> context, Map<String, String> newContext);

    DataKey dataKey(String key, Map<String, String> context);

    default String encrypt(String key, byte[] plaintext) {
        return encrypt(key, plaintext, Map.of());
    }

    default byte[] decrypt(String ciphertext) {
        return decrypt(ciphertext, Map.of());
    }

    default String encryptText(String key, String text, Map<String, String> context) {
        return encrypt(key, text.getBytes(StandardCharsets.UTF_8), context);
    }

    default String encryptText(String key, String text) {
        return encryptText(key, text, Map.of());
    }

    default String decryptText(String ciphertext, Map<String, String> context) {
        return new String(decrypt(ciphertext, context), StandardCharsets.UTF_8);
    }

    default String decryptText(String ciphertext) {
        return decryptText(ciphertext, Map.of());
    }
}
