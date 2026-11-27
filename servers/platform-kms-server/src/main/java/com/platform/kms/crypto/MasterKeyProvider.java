package com.platform.kms.crypto;

import com.platform.kms.config.KmsProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Holds the root-of-trust master keys. Key material is never persisted unwrapped: it is wrapped (AES-GCM) under the
 * active master key, with the key name/version bound in as AAD so wrapped blobs cannot be swapped between keys.
 * Master keys are the only secrets that must come from outside (env / secret store / HSM-backed mount).
 */
@Component
public class MasterKeyProvider {

    public record Wrapped(String masterKeyId, String blob) {}

    private static final SecureRandom RNG = new SecureRandom();
    private final Map<String, SecretKey> keys = new HashMap<>();
    private final String activeId;

    public MasterKeyProvider(KmsProperties props) {
        KmsProperties.Master m = props.getMaster();
        if (m.getKeys().isEmpty() || m.getActive() == null) {
            throw new IllegalStateException(
                    "No master key configured: set platform.kms.master.active and platform.kms.master.keys.<id> "
                            + "(base64, 32 bytes), e.g. PLATFORM_KMS_MASTER_KEYS_M1. Generate with: openssl rand -base64 32");
        }
        m.getKeys().forEach((id, b64) -> {
            byte[] raw = Base64.getDecoder().decode(b64.trim());
            if (raw.length != 32) {
                throw new IllegalStateException("Master key '" + id + "' must be exactly 32 bytes");
            }
            keys.put(id, new SecretKeySpec(raw, "AES"));
        });
        if (!keys.containsKey(m.getActive())) {
            throw new IllegalStateException("Active master key '" + m.getActive() + "' is not in platform.kms.master.keys");
        }
        this.activeId = m.getActive();
    }

    public String activeId() {
        return activeId;
    }

    public Set<String> ids() {
        return Set.copyOf(keys.keySet());
    }

    public Wrapped wrap(byte[] material, String aad) {
        try {
            byte[] iv = new byte[12];
            RNG.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, keys.get(activeId), new GCMParameterSpec(128, iv));
            c.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            byte[] ct = c.doFinal(material);
            byte[] out = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(ct, 0, out, iv.length, ct.length);
            return new Wrapped(activeId, Base64.getEncoder().encodeToString(out));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Key wrap failed", e);
        }
    }

    public byte[] unwrap(String masterKeyId, String blob, String aad) {
        SecretKey mk = keys.get(masterKeyId);
        if (mk == null) {
            throw new IllegalStateException("Master key '" + masterKeyId + "' needed to unwrap key material is not configured");
        }
        try {
            byte[] in = Base64.getDecoder().decode(blob);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, mk, new GCMParameterSpec(128, in, 0, 12));
            c.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            return c.doFinal(in, 12, in.length - 12);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Key unwrap failed (wrong master key or tampered key store)", e);
        }
    }
}
