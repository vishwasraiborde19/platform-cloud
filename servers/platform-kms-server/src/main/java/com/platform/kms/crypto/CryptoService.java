package com.platform.kms.crypto;

import com.platform.kms.audit.Audit;
import com.platform.kms.keys.KeyService;
import com.platform.kms.keys.KeyService.Material;
import com.platform.kms.keys.KmsException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Encryption as a service (AES-256-GCM). Used for data at rest (encrypt fields/blobs, or envelope encryption with
 * generated data keys) and for data in transit (message-level encryption between services, independent of TLS).
 *
 * Ciphertext format: {@code kms:1:<key>:<version>:<base64url(iv || ciphertext || tag)>} - self-describing, so
 * decrypt needs no key hint and keeps working across rotations. The optional encryption context is authenticated
 * (AAD) but not stored: the caller must supply the same context to decrypt (binds ciphertext to a tenant, record, ...).
 */
@Service
public class CryptoService {

    public record DataKey(String keyName, int keyVersion, String plaintext, String ciphertext) {}

    public record Encrypted(String ciphertext, String keyName, int keyVersion) {}

    public record Decrypted(byte[] plaintext, String keyName, int keyVersion) {}

    private static final String PREFIX = "kms:1:";
    private static final int MAX_PLAINTEXT = 4 * 1024 * 1024;
    private static final SecureRandom RNG = new SecureRandom();
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();

    private final KeyService keys;
    private final Audit audit;

    public CryptoService(KeyService keys, Audit audit) {
        this.keys = keys;
        this.audit = audit;
    }

    public Encrypted encrypt(String keyName, byte[] plaintext, Map<String, String> context) {
        if (plaintext.length > MAX_PLAINTEXT) {
            throw new KmsException(HttpStatus.PAYLOAD_TOO_LARGE,
                    "Payload exceeds " + MAX_PLAINTEXT + " bytes; use /data-key and encrypt locally (envelope encryption)");
        }
        Material m = keys.forEncrypt(keyName);
        String ct = seal(keyName, m, plaintext, context);
        audit.log("encrypt", keyName, "version=" + m.version());
        return new Encrypted(ct, keyName, m.version());
    }

    public Decrypted decrypt(String ciphertext, Map<String, String> context, String expectedKey) {
        Parsed p = parse(ciphertext);
        if (expectedKey != null && !expectedKey.equals(p.key)) {
            throw failed();
        }
        byte[] pt = open(p, context);
        audit.log("decrypt", p.key, "version=" + p.version);
        return new Decrypted(pt, p.key, p.version);
    }

    /** Decrypt under the stored version and re-encrypt under the current one without exposing the plaintext. */
    public Encrypted reencrypt(String ciphertext, Map<String, String> sourceContext, Map<String, String> targetContext) {
        Parsed p = parse(ciphertext);
        byte[] pt = open(p, sourceContext);
        try {
            Material m = keys.forEncrypt(p.key);
            String ct = seal(p.key, m, pt, targetContext == null ? sourceContext : targetContext);
            audit.log("reencrypt", p.key, "from=" + p.version + " to=" + m.version());
            return new Encrypted(ct, p.key, m.version());
        } finally {
            Arrays.fill(pt, (byte) 0);
        }
    }

    /** Generates a random 256-bit data key and returns it both in the clear and wrapped under the named key. */
    public DataKey generateDataKey(String keyName, Map<String, String> context, boolean returnPlaintext) {
        byte[] dk = new byte[32];
        RNG.nextBytes(dk);
        try {
            Material m = keys.forEncrypt(keyName);
            String wrapped = seal(keyName, m, dk, context);
            audit.log("generate-data-key", keyName, "version=" + m.version());
            return new DataKey(keyName, m.version(), returnPlaintext ? Base64.getEncoder().encodeToString(dk) : null, wrapped);
        } finally {
            Arrays.fill(dk, (byte) 0);
        }
    }

    public byte[] random(int bytes) {
        if (bytes < 1 || bytes > 1024) {
            throw new KmsException(HttpStatus.BAD_REQUEST, "bytes must be between 1 and 1024");
        }
        byte[] b = new byte[bytes];
        RNG.nextBytes(b);
        return b;
    }

    /** Key name embedded in a ciphertext, so access control can be checked before any crypto happens. */
    public String keyNameOf(String ciphertext) {
        return parse(ciphertext).key;
    }

    // ---- internals -------------------------------------------------------------------------------------------

    private record Parsed(String key, int version, byte[] iv, byte[] body) {}

    private String seal(String keyName, Material m, byte[] pt, Map<String, String> ctx) {
        try {
            byte[] iv = new byte[12];
            RNG.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(m.key(), "AES"), new GCMParameterSpec(128, iv));
            c.updateAAD(aad(keyName, m.version(), ctx));
            byte[] ct = c.doFinal(pt);
            byte[] blob = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, blob, 0, iv.length);
            System.arraycopy(ct, 0, blob, iv.length, ct.length);
            return PREFIX + keyName + ":" + m.version() + ":" + B64.encodeToString(blob);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Encryption failed", e);
        }
    }

    private byte[] open(Parsed p, Map<String, String> ctx) {
        Material m = keys.forDecrypt(p.key, p.version);
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(m.key(), "AES"), new GCMParameterSpec(128, p.iv));
            c.updateAAD(aad(p.key, p.version, ctx));
            return c.doFinal(p.body);
        } catch (GeneralSecurityException e) {
            throw failed();
        }
    }

    private static Parsed parse(String ciphertext) {
        try {
            if (ciphertext == null || !ciphertext.startsWith(PREFIX)) {
                throw failed();
            }
            String[] parts = ciphertext.substring(PREFIX.length()).split(":", 3);
            byte[] blob = Base64.getUrlDecoder().decode(parts[2]);
            if (blob.length < 12 + 16) {
                throw failed();
            }
            return new Parsed(parts[0], Integer.parseInt(parts[1]), Arrays.copyOfRange(blob, 0, 12),
                    Arrays.copyOfRange(blob, 12, blob.length));
        } catch (IllegalArgumentException | ArrayIndexOutOfBoundsException e) {
            throw failed();
        }
    }

    /** One generic error for every decrypt failure so callers cannot use it as an oracle. */
    private static KmsException failed() {
        return new KmsException(HttpStatus.BAD_REQUEST, "Decryption failed");
    }

    private static byte[] aad(String key, int version, Map<String, String> ctx) {
        StringBuilder sb = new StringBuilder("kms|").append(key).append('|').append(version);
        if (ctx != null) {
            // Length-prefixed, sorted: no two distinct contexts serialise identically.
            new TreeMap<>(ctx).forEach((k, v) -> sb.append('|').append(k.length()).append(':').append(k)
                    .append('=').append(v.length()).append(':').append(v));
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }
}
