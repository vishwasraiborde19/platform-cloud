package com.platform.auth.jaas;

import com.platform.auth.core.AuthMethod;
import com.platform.auth.core.AuthProvider;
import com.platform.auth.core.AuthResult;
import com.platform.auth.core.AuthenticationFailedException;
import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.security.auth.Subject;
import javax.security.auth.callback.NameCallback;
import javax.security.auth.callback.PasswordCallback;
import javax.security.auth.callback.UnsupportedCallbackException;
import javax.security.auth.login.AppConfigurationEntry;
import javax.security.auth.login.AppConfigurationEntry.LoginModuleControlFlag;
import javax.security.auth.login.Configuration;
import javax.security.auth.login.LoginContext;
import javax.security.auth.login.LoginException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Username/password authentication through a configurable JAAS LoginModule stack. */
@Component
@ConditionalOnProperty(prefix = "platform.auth.jaas", name = "enabled", havingValue = "true")
public class JaasAuthProvider implements AuthProvider {

    private static final Logger log = LoggerFactory.getLogger(JaasAuthProvider.class);

    private final JaasProperties props;
    private final Configuration configuration;

    public JaasAuthProvider(JaasProperties props) {
        this.props = props;
        if (props.getModules().isEmpty()) {
            throw new IllegalStateException("platform.auth.jaas.enabled=true but no modules are configured");
        }
        List<AppConfigurationEntry> entries = props.getModules().stream()
                .map(m -> new AppConfigurationEntry(m.getClassName(), flag(m.getFlag()), new LinkedHashMap<String, Object>(m.getOptions())))
                .toList();
        AppConfigurationEntry[] array = entries.toArray(new AppConfigurationEntry[0]);
        this.configuration = new Configuration() {
            @Override
            public AppConfigurationEntry[] getAppConfigurationEntry(String name) {
                return props.getAppName().equals(name) ? array : null;
            }
        };
    }

    @Override
    public AuthMethod method() {
        return AuthMethod.JAAS;
    }

    @Override
    public boolean isConfiguredEnabled() {
        return props.isEnabled();
    }

    @Override
    public String displayName() {
        return "Username and password";
    }

    @Override
    public String loginPath() {
        return null;
    }

    @Override
    public boolean usesCredentialForm() {
        return true;
    }

    @Override
    public AuthResult authenticate(HttpServletRequest request, Map<String, String> credentials) {
        String user = credentials.get("username");
        String password = credentials.get("password");
        if (user == null || user.isBlank() || password == null || password.isEmpty()) {
            throw new AuthenticationFailedException("Username and password are required");
        }
        Subject subject = new Subject();
        try {
            LoginContext ctx = new LoginContext(props.getAppName(), subject, callbacks -> {
                for (var cb : callbacks) {
                    if (cb instanceof NameCallback n) n.setName(user);
                    else if (cb instanceof PasswordCallback p) p.setPassword(password.toCharArray());
                    else throw new UnsupportedCallbackException(cb);
                }
            }, configuration);
            ctx.login();
        } catch (LoginException | SecurityException e) {
            log.debug("JAAS login failed for {}: {}", user, e.getMessage());
            throw new AuthenticationFailedException("Invalid credentials");
        }
        String principal = subject.getPrincipals(UserPrincipal.class).stream().map(Principal::getName).findFirst().orElse(user);
        Set<String> roles = new HashSet<>();
        for (Principal p : subject.getPrincipals()) {
            if (p instanceof RolePrincipal || props.getRolePrincipalClasses().contains(p.getClass().getName())) {
                roles.add(p.getName());
            }
        }
        return new AuthResult(principal, roles, Map.of(), AuthMethod.JAAS);
    }

    @Override
    public Map<String, Object> describe() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("appName", props.getAppName());
        m.put("modules", props.getModules().stream().map(x -> Map.of("class", x.getClassName(), "flag", x.getFlag(),
                "optionKeys", x.getOptions().keySet().stream().map(k -> k.startsWith("user.") ? "user.****" : k).distinct().toList())).toList());
        m.put("rolePrincipalClasses", props.getRolePrincipalClasses());
        return m;
    }

    private static LoginModuleControlFlag flag(String f) {
        return switch (f.toUpperCase()) {
            case "REQUISITE" -> LoginModuleControlFlag.REQUISITE;
            case "SUFFICIENT" -> LoginModuleControlFlag.SUFFICIENT;
            case "OPTIONAL" -> LoginModuleControlFlag.OPTIONAL;
            default -> LoginModuleControlFlag.REQUIRED;
        };
    }
}
