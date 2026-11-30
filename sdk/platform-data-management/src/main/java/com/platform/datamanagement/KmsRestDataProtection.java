package com.platform.datamanagement;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;

/** {@link DataProtection} that calls {@code platform-kms-server} over REST (HTTP Basic, use TLS in real use). */
public class KmsRestDataProtection implements DataProtection {

    private static final ObjectMapper JSON = JsonMapper.builderWithJackson2Defaults().build();

    private final RestClient http;

    /** @param http a client whose base URL and credentials already point at the KMS */
    public KmsRestDataProtection(RestClient http) {
        this.http = http;
    }

    private record EncryptRequest(String key, String plaintext, Map<String, String> context) {
    }

    private record DecryptRequest(String ciphertext, Map<String, String> context) {
    }

    private record ReencryptRequest(String ciphertext, Map<String, String> context, Map<String, String> newContext) {
    }

    private record DataKeyRequest(String key, Map<String, String> context, boolean returnPlaintext) {
    }

    private record EncryptResponse(String ciphertext) {
    }

    private record DecryptResponse(String plaintext) {
    }

    private record DataKeyResponse(String keyName, int keyVersion, String plaintext, String ciphertext) {
    }

    @Override
    public String encrypt(String key, byte[] plaintext, Map<String, String> context) {
        EncryptResponse r = post("/api/v1/crypto/encrypt",
                new EncryptRequest(key, Base64.getEncoder().encodeToString(plaintext), orEmpty(context)),
                EncryptResponse.class);
        return r.ciphertext();
    }

    @Override
    public byte[] decrypt(String ciphertext, Map<String, String> context) {
        DecryptResponse r = post("/api/v1/crypto/decrypt",
                new DecryptRequest(ciphertext, orEmpty(context)), DecryptResponse.class);
        return Base64.getDecoder().decode(r.plaintext());
    }

    @Override
    public String reencrypt(String ciphertext, Map<String, String> context, Map<String, String> newContext) {
        EncryptResponse r = post("/api/v1/crypto/reencrypt",
                new ReencryptRequest(ciphertext, orEmpty(context), orEmpty(newContext)), EncryptResponse.class);
        return r.ciphertext();
    }

    @Override
    public DataKey dataKey(String key, Map<String, String> context) {
        DataKeyResponse r = post("/api/v1/crypto/data-key",
                new DataKeyRequest(key, orEmpty(context), true), DataKeyResponse.class);
        return new DataKey(r.keyName(), r.keyVersion(), Base64.getDecoder().decode(r.plaintext()), r.ciphertext());
    }

    private <T> T post(String path, Object body, Class<T> type) {
        try {
            T result = http.post().uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, (request, response) -> {
                        throw new DataProtectionException(response.getStatusCode().value(), messageOf(response.getBody()));
                    })
                    .body(type);
            if (result == null) {
                throw new DataProtectionException(0, "Empty response from the KMS");
            }
            return result;
        } catch (RestClientException e) {
            throw new DataProtectionException(0, "Could not reach the KMS: " + e.getMessage(), e);
        }
    }

    private static String messageOf(InputStream body) {
        try {
            JsonNode node = JSON.readTree(body);
            return node != null && node.hasNonNull("error") ? node.get("error").asString("") : "KMS request failed";
        } catch (JacksonException e) {
            return "KMS request failed";
        }
    }

    private static Map<String, String> orEmpty(Map<String, String> context) {
        return context == null ? Map.of() : context;
    }

    /** Best-effort wipe for plaintext you are done with. */
    public static void wipe(byte[] secret) {
        if (secret != null) {
            Arrays.fill(secret, (byte) 0);
        }
    }
}
