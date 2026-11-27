package com.platform.auth.core;

import com.platform.auth.config.AuthProperties;
import com.platform.auth.config.AuthProperties.ClientApp;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** Registered applications that may initiate authentication (externalised under platform.auth.apps). */
@Service
public class ClientAppService {

    private final AuthProperties props;

    public ClientAppService(AuthProperties props) {
        this.props = props;
    }

    public List<ClientApp> all() {
        return props.getApps();
    }

    public Optional<ClientApp> find(String clientId) {
        if (clientId == null) return Optional.empty();
        return props.getApps().stream().filter(a -> a.isEnabled() && clientId.equals(a.getClientId())).findFirst();
    }

    /** @throws AuthenticationFailedException for unknown apps or wrong secrets (deliberately indistinguishable) */
    public ClientApp authenticate(String clientId, String clientSecret) {
        ClientApp app = find(clientId).orElse(null);
        byte[] expected = app == null || app.getClientSecret() == null ? new byte[]{0} : app.getClientSecret().getBytes(StandardCharsets.UTF_8);
        byte[] given = clientSecret == null ? new byte[0] : clientSecret.getBytes(StandardCharsets.UTF_8);
        boolean ok = MessageDigest.isEqual(expected, given) && app != null && app.getClientSecret() != null;
        if (!ok) throw new AuthenticationFailedException("Invalid client credentials");
        return app;
    }

    public void requireMethodAllowed(ClientApp app, AuthMethod method) {
        if (!app.getAllowedMethods().isEmpty() && !app.getAllowedMethods().contains(method.id())) {
            throw new AuthenticationFailedException("Method not allowed for this application");
        }
    }

    /** Exact match only: no prefix or wildcard matching, which is what makes open-redirect bugs. */
    public boolean isRegisteredRedirect(ClientApp app, String uri) {
        return uri != null && app.getRedirectUris().contains(uri);
    }

    /** A same-origin path: starts with a single slash and cannot be read as a protocol-relative or backslash URL. */
    public static boolean isLocalPath(String path) {
        return path != null && path.startsWith("/") && !path.startsWith("//") && !path.startsWith("/\\")
                && path.chars().noneMatch(c -> c == '\\' || c == '\r' || c == '\n');
    }
}
