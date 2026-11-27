package com.platform.auth.core;

import java.util.Map;

public class AuthenticationFailedException extends RuntimeException {
    private final transient Map<String, String> responseHeaders;

    public AuthenticationFailedException(String message) {
        this(message, Map.of());
    }

    /** @param responseHeaders headers to send with the 401, e.g. WWW-Authenticate: Negotiate */
    public AuthenticationFailedException(String message, Map<String, String> responseHeaders) {
        super(message);
        this.responseHeaders = responseHeaders;
    }

    public Map<String, String> responseHeaders() {
        return responseHeaders;
    }
}
