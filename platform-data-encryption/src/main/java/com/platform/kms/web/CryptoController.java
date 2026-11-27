package com.platform.kms.web;

import com.platform.kms.crypto.CryptoService;
import com.platform.kms.crypto.CryptoService.DataKey;
import com.platform.kms.crypto.CryptoService.Decrypted;
import com.platform.kms.crypto.CryptoService.Encrypted;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** Encryption as a service (role KEY_USER + per-client key allow-list). Binary data is base64 (standard alphabet). */
@RestController
@RequestMapping("/api/v1/crypto")
public class CryptoController {

    public record EncryptRequest(@NotBlank String key, @NotBlank String plaintext, Map<String, String> context) {}

    public record DecryptRequest(@NotBlank String ciphertext, Map<String, String> context, String key) {}

    public record ReencryptRequest(@NotBlank String ciphertext, Map<String, String> context,
                                   Map<String, String> newContext) {}

    public record DataKeyRequest(@NotBlank String key, Map<String, String> context, Boolean returnPlaintext) {}

    public record DecryptResponse(String plaintext, String key, int keyVersion) {}

    private final CryptoService crypto;
    private final AccessPolicy access;

    public CryptoController(CryptoService crypto, AccessPolicy access) {
        this.crypto = crypto;
        this.access = access;
    }

    @PostMapping("/encrypt")
    Encrypted encrypt(@Valid @RequestBody EncryptRequest r) {
        access.checkKey(r.key());
        return crypto.encrypt(r.key(), Base64.getDecoder().decode(r.plaintext()), r.context());
    }

    @PostMapping("/decrypt")
    DecryptResponse decrypt(@Valid @RequestBody DecryptRequest r) {
        access.checkKey(crypto.keyNameOf(r.ciphertext()));
        Decrypted d = crypto.decrypt(r.ciphertext(), r.context(), r.key());
        try {
            return new DecryptResponse(Base64.getEncoder().encodeToString(d.plaintext()), d.keyName(), d.keyVersion());
        } finally {
            Arrays.fill(d.plaintext(), (byte) 0);
        }
    }

    /** Move ciphertext onto the current key version (use after rotation) without the plaintext leaving the service. */
    @PostMapping("/reencrypt")
    Encrypted reencrypt(@Valid @RequestBody ReencryptRequest r) {
        access.checkKey(crypto.keyNameOf(r.ciphertext()));
        return crypto.reencrypt(r.ciphertext(), r.context(), r.newContext());
    }

    /** Envelope encryption: encrypt big/streamed data locally with the plaintext data key, store the wrapped one. */
    @PostMapping("/data-key")
    DataKey dataKey(@Valid @RequestBody DataKeyRequest r) {
        access.checkKey(r.key());
        return crypto.generateDataKey(r.key(), r.context(), r.returnPlaintext() == null || r.returnPlaintext());
    }

    @GetMapping("/random")
    Map<String, String> random(@RequestParam(defaultValue = "32") int bytes) {
        return Map.of("random", Base64.getEncoder().encodeToString(crypto.random(bytes)));
    }
}
