package com.platform.auth.core;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Single entry point that dispatches to the configured model; the web layer never talks to providers directly. */
@Service
public class PlatformAuthService {

    private final ProviderRegistry registry;

    public PlatformAuthService(ProviderRegistry registry) {
        this.registry = registry;
    }

    public AuthResult authenticate(AuthMethod method, HttpServletRequest request, Map<String, String> credentials) {
        return registry.require(method).authenticate(request, credentials);
    }
}
