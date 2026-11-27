package com.platform.auth.core;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;

/**
 * SPI implemented once per authentication model. Providers only see the request and supplied credentials and never
 * know about sessions, tokens or UI.
 */
public interface AuthProvider {

    AuthMethod method();

    /** Config-driven enablement; the admin screen can additionally override this at runtime. */
    boolean isConfiguredEnabled();

    /** Label for the login page. */
    String displayName();

    /**
     * Where the login page sends the browser for this model (SPNEGO challenge, IdP redirect, ...).
     * {@code null} when the model is driven by the credential form.
     */
    String loginPath();

    /** True if this model is driven by posting username/password to /login. */
    default boolean usesCredentialForm() {
        return false;
    }

    /** @throws AuthenticationFailedException when the request carries no valid credentials for this model */
    AuthResult authenticate(HttpServletRequest request, Map<String, String> credentials);

    /** Effective configuration with secrets masked, for the admin screen. */
    Map<String, Object> describe();
}
