package com.platform.auth.cert;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * X.509 client certificate settings (config/auth/cert.yml). Trust (which CAs are accepted) is enforced by the TLS
 * layer via server.ssl.client-auth / trust-store; this model maps an already-verified certificate to a principal.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "platform.auth.cert")
public class CertProperties {
    private boolean enabled = false;
    /** Regex applied to the subject DN; group 1 becomes the principal name. */
    private String principalRegex = "CN=(.*?)(?:,|$)";
    /** Optional allow-list of issuer DN regexes (full match). Empty = any issuer the TLS trust store accepts. */
    private List<String> allowedIssuerPatterns = new ArrayList<>();
    private Set<String> defaultRoles = new HashSet<>();
    /** Per-principal additional roles. */
    private Map<String, Set<String>> principalRoles = new HashMap<>();
}
