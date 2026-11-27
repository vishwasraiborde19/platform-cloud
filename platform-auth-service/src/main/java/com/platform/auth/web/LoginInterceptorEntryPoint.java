package com.platform.auth.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * The login interceptor: any unauthenticated browser request for a protected page is parked as a "return to"
 * target and redirected to the login page. API callers get a plain 401 instead.
 */
public class LoginInterceptorEntryPoint implements AuthenticationEntryPoint {

    @Override
    public void commence(HttpServletRequest req, HttpServletResponse res, AuthenticationException ex) throws IOException {
        String path = req.getRequestURI().substring(req.getContextPath().length());
        if (path.startsWith("/api/")) {
            res.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        String returnTo = req.getQueryString() == null ? path : path + "?" + req.getQueryString();
        String url = UriComponentsBuilder.fromPath(req.getContextPath() + "/login").queryParam("returnTo", returnTo)
                .build().encode().toUriString();
        res.sendRedirect(url);
    }
}
