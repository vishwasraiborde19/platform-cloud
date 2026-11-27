package com.platform.auth.kerberos;

import com.platform.auth.core.AuthMethod;
import com.platform.auth.core.AuthProvider;
import com.platform.auth.core.AuthResult;
import com.platform.auth.core.AuthenticationFailedException;
import jakarta.servlet.http.HttpServletRequest;
import java.security.PrivilegedExceptionAction;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import javax.security.auth.Subject;
import javax.security.auth.login.AppConfigurationEntry;
import javax.security.auth.login.Configuration;
import javax.security.auth.login.LoginContext;
import org.ietf.jgss.GSSContext;
import org.ietf.jgss.GSSCredential;
import org.ietf.jgss.GSSException;
import org.ietf.jgss.GSSManager;
import org.ietf.jgss.Oid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** SPNEGO/Kerberos acceptor using the JDK's GSS-API; the service logs in from a keytab via JAAS (Krb5LoginModule). */
@Component
@ConditionalOnProperty(prefix = "platform.auth.kerberos", name = "enabled", havingValue = "true")
public class KerberosAuthProvider implements AuthProvider {

    private static final Logger log = LoggerFactory.getLogger(KerberosAuthProvider.class);
    private static final String NEGOTIATE = "Negotiate";

    private final KerberosProperties props;
    private volatile Subject serviceSubject;

    public KerberosAuthProvider(KerberosProperties props) {
        this.props = props;
        if (props.getServicePrincipal() == null || props.getKeytabPath() == null) {
            throw new IllegalStateException("platform.auth.kerberos requires service-principal and keytab-path");
        }
        if (props.getKrb5Conf() != null) System.setProperty("java.security.krb5.conf", props.getKrb5Conf());
    }

    @Override
    public AuthMethod method() {
        return AuthMethod.KERBEROS;
    }

    @Override
    public boolean isConfiguredEnabled() {
        return props.isEnabled();
    }

    @Override
    public String displayName() {
        return "Windows / Kerberos single sign-on";
    }

    @Override
    public String loginPath() {
        return "/login/kerberos";
    }

    @Override
    public AuthResult authenticate(HttpServletRequest request, Map<String, String> credentials) {
        String header = request.getHeader("Authorization");
        if (header == null || !header.regionMatches(true, 0, NEGOTIATE + " ", 0, NEGOTIATE.length() + 1)) {
            // No token yet: ask the browser to start SPNEGO.
            throw new AuthenticationFailedException("Kerberos token required", Map.of("WWW-Authenticate", NEGOTIATE));
        }
        byte[] token;
        try {
            token = Base64.getDecoder().decode(header.substring(NEGOTIATE.length()).trim());
        } catch (IllegalArgumentException e) {
            throw new AuthenticationFailedException("Malformed Negotiate token");
        }
        try {
            Accepted accepted = Subject.doAs(subject(), (PrivilegedExceptionAction<Accepted>) () -> accept(token));
            String name = accepted.principal();
            if (props.isStripRealm() && name.contains("@")) name = name.substring(0, name.indexOf('@'));
            Set<String> roles = new HashSet<>(props.getDefaultRoles());
            roles.addAll(props.getPrincipalRoles().getOrDefault(name, Set.of()));
            Map<String, String> headers = accepted.responseToken() == null ? Map.of()
                    : Map.of("WWW-Authenticate", NEGOTIATE + " " + Base64.getEncoder().encodeToString(accepted.responseToken()));
            if (!accepted.established()) {
                throw new AuthenticationFailedException("Kerberos negotiation incomplete", headers);
            }
            return new AuthResult(name, roles, Map.of("krb_principal", accepted.principal()), AuthMethod.KERBEROS);
        } catch (AuthenticationFailedException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Kerberos authentication failed: {}", e.toString());
            throw new AuthenticationFailedException("Kerberos authentication failed");
        }
    }

    private Accepted accept(byte[] token) throws GSSException {
        GSSManager manager = GSSManager.getInstance();
        Oid spnego = new Oid("1.3.6.1.5.5.2");
        GSSCredential cred = manager.createCredential(null, GSSCredential.INDEFINITE_LIFETIME, spnego, GSSCredential.ACCEPT_ONLY);
        GSSContext ctx = manager.createContext(cred);
        try {
            byte[] out = ctx.acceptSecContext(token, 0, token.length);
            String src = ctx.isEstablished() ? ctx.getSrcName().toString() : null;
            return new Accepted(src, out, ctx.isEstablished());
        } finally {
            ctx.dispose();
            cred.dispose();
        }
    }

    private Subject subject() throws Exception {
        Subject s = serviceSubject;
        if (s == null) {
            synchronized (this) {
                if (serviceSubject == null) {
                    Map<String, Object> opts = new HashMap<>();
                    opts.put("useKeyTab", "true");
                    opts.put("keyTab", props.getKeytabPath());
                    opts.put("principal", props.getServicePrincipal());
                    opts.put("storeKey", "true");
                    opts.put("isInitiator", "false");
                    opts.put("doNotPrompt", "true");
                    opts.put("debug", String.valueOf(props.isDebug()));
                    AppConfigurationEntry[] entry = {new AppConfigurationEntry("com.sun.security.auth.module.Krb5LoginModule",
                            AppConfigurationEntry.LoginModuleControlFlag.REQUIRED, opts)};
                    LoginContext lc = new LoginContext("platform-kerberos", new Subject(), null, new Configuration() {
                        @Override
                        public AppConfigurationEntry[] getAppConfigurationEntry(String name) {
                            return entry;
                        }
                    });
                    lc.login();
                    serviceSubject = lc.getSubject();
                }
                s = serviceSubject;
            }
        }
        return s;
    }

    @Override
    public Map<String, Object> describe() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("servicePrincipal", props.getServicePrincipal());
        m.put("keytabPath", props.getKeytabPath());
        m.put("krb5Conf", props.getKrb5Conf());
        m.put("stripRealm", props.isStripRealm());
        m.put("defaultRoles", props.getDefaultRoles());
        return m;
    }

    private record Accepted(String principal, byte[] responseToken, boolean established) {
    }
}
