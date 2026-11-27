package com.platform.auth.jwt;

import com.nimbusds.jwt.JWTClaimsSet;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Authenticates requests carrying "Authorization: Bearer &lt;platform JWT&gt;" (JWT model for this service's own APIs). */
public class JwtBearerFilter extends OncePerRequestFilter {

    private final JwtService jwt;

    public JwtBearerFilter(JwtService jwt) {
        this.jwt = jwt;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String header = req.getHeader("Authorization");
        if (header != null && header.regionMatches(true, 0, "Bearer ", 0, 7)
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            jwt.validate(header.substring(7).trim()).ifPresent(c -> authenticate(c));
        }
        chain.doFilter(req, res);
    }

    private void authenticate(JWTClaimsSet c) {
        List<String> roles = c.getClaim("roles") instanceof List<?> l ? l.stream().map(Object::toString).toList() : List.of();
        var auth = UsernamePasswordAuthenticationToken.authenticated(c.getSubject(), null,
                roles.stream().map(r -> new SimpleGrantedAuthority(r.startsWith("ROLE_") ? r : "ROLE_" + r)).toList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
