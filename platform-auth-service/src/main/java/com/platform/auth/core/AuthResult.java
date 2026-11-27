package com.platform.auth.core;

import java.util.Map;
import java.util.Set;

/** Outcome of a successful authentication, independent of the model that produced it. */
public record AuthResult(String principal, Set<String> roles, Map<String, Object> attributes, AuthMethod method) {
}
