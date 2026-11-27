package com.platform.auth.config;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cross-cutting settings (prefix {@code platform.auth}). Per-model settings live in their own property classes
 * and files: platform.auth.jwt / jaas / saml / cert / kerberos.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "platform.auth")
public class AuthProperties {

    private Admin admin = new Admin();
    /** Applications allowed to initiate authentication against this service. */
    private List<ClientApp> apps = new ArrayList<>();

    @Getter
    @Setter
    public static class Admin {
        /** Principals (from any auth model) that get ROLE_PLATFORM_ADMIN and can use /admin. */
        private Set<String> principals = new HashSet<>();
        /** Roles (from any auth model) that also grant admin. */
        private Set<String> roles = new HashSet<>(Set.of("PLATFORM_ADMIN"));
    }

    @Getter
    @Setter
    public static class ClientApp {
        private String clientId;
        private String clientSecret;
        private String name;
        /** Exact-match redirect URIs for the browser-based (authorize/exchange) flow. */
        private List<String> redirectUris = new ArrayList<>();
        /** Methods this app may use; empty means all. */
        private Set<String> allowedMethods = new HashSet<>();
        private boolean enabled = true;
    }
}
