package com.platform.auth.web;

import com.platform.auth.config.AuthProperties;
import com.platform.auth.core.AuthCodeStore;
import com.platform.auth.core.AuthResult;
import com.platform.auth.core.ClientAppService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Common tail of every interactive login, whatever model authenticated the user: start the session, then either
 * hand an app its one-time code or send the browser back where it was going.
 */
@Component
public class LoginCompletion {

    public static final String ADMIN_ROLE = "PLATFORM_ADMIN";

    private final SecurityContextRepository repository = new HttpSessionSecurityContextRepository();
    private final AuthProperties props;
    private final AuthCodeStore codes;

    public LoginCompletion(AuthProperties props, AuthCodeStore codes) {
        this.props = props;
        this.codes = codes;
    }

    public void complete(HttpServletRequest req, HttpServletResponse res, AuthResult result) throws IOException {
        Set<String> roles = new HashSet<>(result.roles());
        if (props.getAdmin().getPrincipals().contains(result.principal())
                || roles.stream().anyMatch(props.getAdmin().getRoles()::contains)) {
            roles.add(ADMIN_ROLE);
        }
        Authentication auth = UsernamePasswordAuthenticationToken.authenticated(result.principal(), null,
                roles.stream().map(r -> new SimpleGrantedAuthority(r.startsWith("ROLE_") ? r : "ROLE_" + r)).collect(Collectors.toSet()));

        HttpSession existing = req.getSession(false);
        PendingRequest pending = existing == null ? null : (PendingRequest) existing.getAttribute(PendingRequest.SESSION_KEY);
        if (existing != null) req.changeSessionId(); // prevent session fixation

        SecurityContext ctx = SecurityContextHolder.createEmptyContext();
        ctx.setAuthentication(auth);
        SecurityContextHolder.setContext(ctx);
        repository.saveContext(ctx, req, res);

        if (pending != null) req.getSession().removeAttribute(PendingRequest.SESSION_KEY);
        if (pending != null && pending.isAppFlow()) {
            String code = codes.create(result, pending.clientId());
            UriComponentsBuilder b = UriComponentsBuilder.fromUriString(pending.redirectUri()).queryParam("code", code);
            if (pending.state() != null) b.queryParam("state", pending.state());
            res.sendRedirect(b.build().encode().toUriString());
            return;
        }
        String target = pending != null && ClientAppService.isLocalPath(pending.returnTo()) ? pending.returnTo() : "/";
        res.sendRedirect(req.getContextPath() + target);
    }
}
