package com.platform.auth.core;

/** Logical authentication models. Each one lives in its own package and is configured in its own file. */
public enum AuthMethod {
    JAAS, SAML, CERT, KERBEROS;

    public String id() {
        return name().toLowerCase();
    }

    public static AuthMethod from(String id) {
        for (AuthMethod m : values()) {
            if (m.id().equalsIgnoreCase(id)) return m;
        }
        throw new AuthenticationFailedException("Unknown authentication method: " + id);
    }
}
