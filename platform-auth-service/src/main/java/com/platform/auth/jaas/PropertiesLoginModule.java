package com.platform.auth.jaas;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.security.auth.Subject;
import javax.security.auth.callback.Callback;
import javax.security.auth.callback.CallbackHandler;
import javax.security.auth.callback.NameCallback;
import javax.security.auth.callback.PasswordCallback;
import javax.security.auth.callback.UnsupportedCallbackException;
import javax.security.auth.login.FailedLoginException;
import javax.security.auth.login.LoginException;
import javax.security.auth.spi.LoginModule;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Small built-in LoginModule backed by options, intended for development and tests. Production stacks should
 * configure a real module (LDAP, database, ...) instead.
 * <p>
 * Option format: {@code user.<name>=<password>,<ROLE>,<ROLE>}; the password uses Spring's {id} prefix, e.g.
 * {@code {bcrypt}$2a$...} or {@code {noop}secret}.
 */
public class PropertiesLoginModule implements LoginModule {

    private static final PasswordEncoder ENCODER = PasswordEncoderFactories.createDelegatingPasswordEncoder();

    private Subject subject;
    private CallbackHandler handler;
    private Map<String, ?> options;
    private String username;
    private final Set<String> roles = new HashSet<>();
    private boolean succeeded;

    @Override
    public void initialize(Subject subject, CallbackHandler handler, Map<String, ?> sharedState, Map<String, ?> options) {
        this.subject = subject;
        this.handler = handler;
        this.options = options;
    }

    @Override
    public boolean login() throws LoginException {
        NameCallback name = new NameCallback("user");
        PasswordCallback pw = new PasswordCallback("password", false);
        try {
            handler.handle(new Callback[]{name, pw});
        } catch (IOException | UnsupportedCallbackException e) {
            throw new LoginException(e.getMessage());
        }
        String user = name.getName();
        char[] supplied = pw.getPassword();
        pw.clearPassword();
        Object entry = user == null ? null : options.get("user." + user);
        // Always run the encoder so unknown users cost the same as wrong passwords.
        String[] parts = entry == null ? new String[]{"{noop}", ""} : entry.toString().split(",");
        boolean ok = supplied != null && ENCODER.matches(new String(supplied), parts[0].trim());
        if (entry == null || !ok) {
            throw new FailedLoginException("Invalid credentials");
        }
        username = user;
        Arrays.stream(parts).skip(1).map(String::trim).filter(s -> !s.isEmpty()).forEach(roles::add);
        succeeded = true;
        return true;
    }

    @Override
    public boolean commit() {
        if (!succeeded) return false;
        subject.getPrincipals().add(new UserPrincipal(username));
        roles.forEach(r -> subject.getPrincipals().add(new RolePrincipal(r)));
        return true;
    }

    @Override
    public boolean abort() {
        succeeded = false;
        username = null;
        roles.clear();
        return true;
    }

    @Override
    public boolean logout() {
        subject.getPrincipals().removeIf(p -> p instanceof UserPrincipal || p instanceof RolePrincipal);
        return abort();
    }
}
