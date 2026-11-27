package com.platform.auth.core;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** Holds every {@link AuthProvider} bean plus the admin's runtime enable/disable overrides. */
@Component
public class ProviderRegistry {

    private final Map<AuthMethod, AuthProvider> providers = new EnumMap<>(AuthMethod.class);
    private final Map<AuthMethod, Boolean> overrides = new ConcurrentHashMap<>();

    public ProviderRegistry(List<AuthProvider> beans) {
        beans.forEach(p -> providers.put(p.method(), p));
    }

    public List<AuthProvider> all() {
        return providers.values().stream().sorted(Comparator.comparing(AuthProvider::method)).toList();
    }

    public List<AuthProvider> active() {
        return all().stream().filter(this::isActive).toList();
    }

    public Optional<AuthProvider> find(AuthMethod method) {
        return Optional.ofNullable(providers.get(method));
    }

    public AuthProvider require(AuthMethod method) {
        AuthProvider p = providers.get(method);
        if (p == null || !isActive(p)) {
            throw new AuthenticationFailedException("Authentication method not available: " + method.id());
        }
        return p;
    }

    public boolean isActive(AuthProvider p) {
        return overrides.getOrDefault(p.method(), p.isConfiguredEnabled());
    }

    /** Runtime override; only models present in configuration have a provider bean to toggle. */
    public void setActive(AuthMethod method, boolean active) {
        if (!providers.containsKey(method)) {
            throw new IllegalArgumentException(method.id() + " is not enabled in configuration");
        }
        overrides.put(method, active);
    }
}
