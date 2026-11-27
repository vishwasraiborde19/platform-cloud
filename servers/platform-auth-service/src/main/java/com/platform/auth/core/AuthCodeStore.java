package com.platform.auth.core;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Single-use, short-lived codes handed to apps through the browser redirect so tokens never travel in URLs.
 * In-memory: use a shared store (e.g. Redis) before running more than one instance.
 */
@Component
public class AuthCodeStore {

    private static final Duration TTL = Duration.ofSeconds(60);
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Entry> codes = new ConcurrentHashMap<>();

    public String create(AuthResult result, String clientId) {
        byte[] b = new byte[32];
        random.nextBytes(b);
        String code = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
        codes.put(code, new Entry(result, clientId, Instant.now().plus(TTL)));
        return code;
    }

    /** Removes the code whether or not it matches, so a code can be tried only once. */
    public Optional<AuthResult> consume(String code, String clientId) {
        if (code == null) return Optional.empty();
        Entry e = codes.remove(code);
        if (e == null || e.expires().isBefore(Instant.now()) || !e.clientId().equals(clientId)) return Optional.empty();
        return Optional.of(e.result());
    }

    @Scheduled(fixedDelay = 60_000)
    void purge() {
        Instant now = Instant.now();
        codes.values().removeIf(e -> e.expires().isBefore(now));
    }

    private record Entry(AuthResult result, String clientId, Instant expires) {
    }
}
