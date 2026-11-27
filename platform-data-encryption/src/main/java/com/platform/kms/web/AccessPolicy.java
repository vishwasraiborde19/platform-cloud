package com.platform.kms.web;

import com.platform.kms.config.KmsProperties;
import com.platform.kms.keys.KmsException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Per-client key allow-list for crypto operations (on top of the KEY_USER role). */
@Component
public class AccessPolicy {
    private final KmsProperties props;

    public AccessPolicy(KmsProperties props) {
        this.props = props;
    }

    public void checkKey(String keyName) {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        boolean ok = a != null && props.getClients().stream()
                .filter(c -> c.getId().equals(a.getName()))
                .anyMatch(c -> c.getAllowedKeys().stream().anyMatch(p -> matches(p, keyName)));
        if (!ok) {
            throw new KmsException(HttpStatus.FORBIDDEN, "Client is not allowed to use key '" + keyName + "'");
        }
    }

    private static boolean matches(String pattern, String name) {
        if (pattern.equals("*")) {
            return true;
        }
        return pattern.endsWith("*") ? name.startsWith(pattern.substring(0, pattern.length() - 1)) : pattern.equals(name);
    }
}
