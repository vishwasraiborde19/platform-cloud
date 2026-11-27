package com.platform.auth.web;

import java.io.Serializable;

/**
 * What the browser was trying to do before being sent to the login page. Kept in the HTTP session so it survives
 * redirects to an IdP and back. Either a local path, or an application-initiated flow (clientId + redirectUri).
 */
public record PendingRequest(String returnTo, String clientId, String redirectUri, String state) implements Serializable {

    public static final String SESSION_KEY = "PLATFORM_AUTH_PENDING";

    public static PendingRequest local(String path) {
        return new PendingRequest(path, null, null, null);
    }

    public boolean isAppFlow() {
        return clientId != null;
    }
}
