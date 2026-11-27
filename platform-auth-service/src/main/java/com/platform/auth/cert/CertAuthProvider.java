package com.platform.auth.cert;

import com.platform.auth.core.AuthMethod;
import com.platform.auth.core.AuthProvider;
import com.platform.auth.core.AuthResult;
import com.platform.auth.core.AuthenticationFailedException;
import jakarta.servlet.http.HttpServletRequest;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Authenticates the TLS client certificate presented on the connection. */
@Component
@ConditionalOnProperty(prefix = "platform.auth.cert", name = "enabled", havingValue = "true")
public class CertAuthProvider implements AuthProvider {

    private static final String CERT_ATTR = "jakarta.servlet.request.X509Certificate";

    private final CertProperties props;
    private final Pattern principalPattern;

    public CertAuthProvider(CertProperties props) {
        this.props = props;
        this.principalPattern = Pattern.compile(props.getPrincipalRegex());
    }

    @Override
    public AuthMethod method() {
        return AuthMethod.CERT;
    }

    @Override
    public boolean isConfiguredEnabled() {
        return props.isEnabled();
    }

    @Override
    public String displayName() {
        return "Client certificate";
    }

    @Override
    public String loginPath() {
        return "/login/cert";
    }

    @Override
    public AuthResult authenticate(HttpServletRequest request, Map<String, String> credentials) {
        Object attr = request.getAttribute(CERT_ATTR);
        if (!(attr instanceof X509Certificate[] chain) || chain.length == 0) {
            throw new AuthenticationFailedException("No client certificate presented");
        }
        X509Certificate cert = chain[0];
        try {
            cert.checkValidity();
        } catch (CertificateException e) {
            throw new AuthenticationFailedException("Client certificate is not valid: " + e.getMessage());
        }
        String issuer = cert.getIssuerX500Principal().getName();
        if (!props.getAllowedIssuerPatterns().isEmpty()
                && props.getAllowedIssuerPatterns().stream().noneMatch(p -> issuer.matches(p))) {
            throw new AuthenticationFailedException("Certificate issuer not allowed");
        }
        String subject = cert.getSubjectX500Principal().getName();
        Matcher m = principalPattern.matcher(subject);
        if (!m.find() || m.groupCount() < 1 || m.group(1).isBlank()) {
            throw new AuthenticationFailedException("Cannot derive principal from certificate subject");
        }
        String principal = m.group(1);
        Set<String> roles = new HashSet<>(props.getDefaultRoles());
        roles.addAll(props.getPrincipalRoles().getOrDefault(principal, Set.of()));
        return new AuthResult(principal, roles,
                Map.of("cert_subject", subject, "cert_issuer", issuer, "cert_serial", cert.getSerialNumber().toString(16)),
                AuthMethod.CERT);
    }

    @Override
    public Map<String, Object> describe() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("principalRegex", props.getPrincipalRegex());
        m.put("allowedIssuerPatterns", props.getAllowedIssuerPatterns());
        m.put("defaultRoles", props.getDefaultRoles());
        m.put("principalRoleMappings", props.getPrincipalRoles().size());
        return m;
    }
}
