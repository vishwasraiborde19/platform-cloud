package com.platform.auth.saml;

import com.platform.auth.core.AuthMethod;
import com.platform.auth.core.AuthProvider;
import com.platform.auth.core.AuthResult;
import com.platform.auth.core.AuthenticationFailedException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * SAML is a browser redirect flow handled by Spring Security's saml2Login filters (see {@link SamlConfig});
 * this provider exists so the model shows up on the login page and in the admin screen.
 */
@Component
@ConditionalOnProperty(prefix = "platform.auth.saml", name = "enabled", havingValue = "true")
public class SamlAuthProvider implements AuthProvider {

    private final SamlProperties props;

    public SamlAuthProvider(SamlProperties props) {
        this.props = props;
    }

    @Override
    public AuthMethod method() {
        return AuthMethod.SAML;
    }

    @Override
    public boolean isConfiguredEnabled() {
        return props.isEnabled();
    }

    @Override
    public String displayName() {
        return "Single sign-on (SAML)";
    }

    @Override
    public String loginPath() {
        return "/login/saml";
    }

    @Override
    public AuthResult authenticate(HttpServletRequest request, Map<String, String> credentials) {
        throw new AuthenticationFailedException("SAML is browser-only; use the login page");
    }

    @Override
    public Map<String, Object> describe() {
        Map<String, Object> m = new LinkedHashMap<>();
        props.getIdps().forEach((id, idp) -> m.put(id, Map.of("metadataLocation", String.valueOf(idp.getMetadataLocation()),
                "roleAttribute", String.valueOf(idp.getRoleAttribute()))));
        return m;
    }
}
