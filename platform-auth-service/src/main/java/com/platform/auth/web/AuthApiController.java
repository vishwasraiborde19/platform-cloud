package com.platform.auth.web;

import com.nimbusds.jwt.JWTClaimsSet;
import com.platform.auth.config.AuthProperties.ClientApp;
import com.platform.auth.core.AuthCodeStore;
import com.platform.auth.core.AuthMethod;
import com.platform.auth.core.AuthResult;
import com.platform.auth.core.AuthenticationFailedException;
import com.platform.auth.core.ClientAppService;
import com.platform.auth.core.PlatformAuthService;
import com.platform.auth.core.ProviderRegistry;
import com.platform.auth.jwt.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Backend API for application-initiated authentication.
 * <ul>
 *   <li>Browser apps: send the user to {@code /authorize}, receive a one-time {@code code} on the registered
 *       redirect URI, exchange it at {@code /token}.</li>
 *   <li>Backend apps: post credentials (or present a client cert / Kerberos ticket) straight to {@code /token}.</li>
 *   <li>Resource servers: verify tokens locally via /.well-known/jwks.json, or call {@code /introspect}.</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthApiController {

    private final ProviderRegistry registry;
    private final PlatformAuthService auth;
    private final ClientAppService apps;
    private final AuthCodeStore codes;
    private final JwtService jwt;

    public AuthApiController(ProviderRegistry registry, PlatformAuthService auth, ClientAppService apps,
                             AuthCodeStore codes, JwtService jwt) {
        this.registry = registry;
        this.auth = auth;
        this.apps = apps;
        this.codes = codes;
        this.jwt = jwt;
    }

    @GetMapping("/methods")
    public List<Map<String, Object>> methods() {
        return registry.active().stream().map(p -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.method().id());
            m.put("name", p.displayName());
            m.put("interactive", p.loginPath() != null || p.usesCredentialForm());
            return m;
        }).toList();
    }

    @GetMapping("/authorize")
    public void authorize(@RequestParam("client_id") String clientId, @RequestParam("redirect_uri") String redirectUri,
                          @RequestParam(required = false) String state, HttpServletRequest req,
                          HttpServletResponse res) throws IOException {
        ClientApp app = apps.find(clientId).orElse(null);
        // Never redirect to an unvalidated URI, not even to report an error.
        if (app == null || !apps.isRegisteredRedirect(app, redirectUri)) {
            res.sendError(HttpServletResponse.SC_BAD_REQUEST, "Unknown client or redirect_uri");
            return;
        }
        req.getSession().setAttribute(PendingRequest.SESSION_KEY, new PendingRequest(null, clientId, redirectUri, state));
        res.sendRedirect(req.getContextPath() + "/login");
    }

    @PostMapping("/token")
    public Map<String, Object> token(@RequestBody Map<String, String> body, HttpServletRequest req) {
        ClientApp app = apps.authenticate(body.get("client_id"), body.get("client_secret"));
        String grant = body.getOrDefault("grant_type", "");
        AuthResult result;
        switch (grant) {
            case "authorization_code" -> result = codes.consume(body.get("code"), app.getClientId())
                    .orElseThrow(() -> new AuthenticationFailedException("Invalid or expired code"));
            case "credentials" -> {
                AuthMethod method = AuthMethod.from(body.get("method"));
                apps.requireMethodAllowed(app, method);
                Map<String, String> creds = new HashMap<>(body);
                result = auth.authenticate(method, req, creds);
            }
            default -> throw new AuthenticationFailedException("Unsupported grant_type");
        }
        apps.requireMethodAllowed(app, result.method());
        JwtService.IssuedToken t = jwt.issue(result, app.getClientId());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("access_token", t.token());
        out.put("token_type", "Bearer");
        out.put("expires_at", t.expiresAt().toString());
        return out;
    }

    @PostMapping("/introspect")
    public Map<String, Object> introspect(@RequestBody Map<String, String> body) {
        apps.authenticate(body.get("client_id"), body.get("client_secret"));
        String token = body.get("token");
        JWTClaimsSet claims = token == null ? null : jwt.validate(token).orElse(null);
        if (claims == null) return Map.of("active", false);
        Map<String, Object> out = new LinkedHashMap<>(claims.getClaims());
        out.put("active", true);
        return out;
    }

    @ExceptionHandler(AuthenticationFailedException.class)
    ResponseEntity<Map<String, String>> unauthorized(AuthenticationFailedException e) {
        ResponseEntity.BodyBuilder b = ResponseEntity.status(HttpStatus.UNAUTHORIZED);
        e.responseHeaders().forEach(b::header);
        return b.body(Map.of("error", e.getMessage()));
    }
}
