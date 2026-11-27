package com.platform.auth.web;

import com.platform.auth.core.AuthMethod;
import com.platform.auth.core.AuthProvider;
import com.platform.auth.core.AuthResult;
import com.platform.auth.core.AuthenticationFailedException;
import com.platform.auth.core.ClientAppService;
import com.platform.auth.core.PlatformAuthService;
import com.platform.auth.core.ProviderRegistry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Browser login: the page itself plus the endpoints it posts to / links to. */
@Controller
public class LoginController {

    private final ProviderRegistry registry;
    private final PlatformAuthService auth;
    private final LoginCompletion completion;

    public LoginController(ProviderRegistry registry, PlatformAuthService auth, LoginCompletion completion) {
        this.registry = registry;
        this.auth = auth;
        this.completion = completion;
    }

    @GetMapping("/login")
    public String page(@RequestParam(required = false) String returnTo, HttpServletRequest req, Model model) {
        // Only same-origin paths are remembered; an app flow already stored its own pending request.
        if (ClientAppService.isLocalPath(returnTo)) {
            req.getSession().setAttribute(PendingRequest.SESSION_KEY, PendingRequest.local(returnTo));
        }
        return render(model, null);
    }

    @PostMapping("/login")
    public String submit(@RequestParam String username, @RequestParam String password,
                         HttpServletRequest req, HttpServletResponse res, Model model) throws IOException {
        try {
            AuthResult result = auth.authenticate(AuthMethod.JAAS, req, Map.of("username", username, "password", password));
            completion.complete(req, res, result);
            return null;
        } catch (AuthenticationFailedException e) {
            res.setStatus(HttpStatus.UNAUTHORIZED.value());
            return render(model, "Sign in failed. Check your credentials and try again.");
        }
    }

    /** Header/connection-driven models: client certificate and Kerberos. SAML has its own redirect flow. */
    @GetMapping("/login/{method:cert|kerberos}")
    public String integrated(@PathVariable String method, HttpServletRequest req, HttpServletResponse res, Model model) throws IOException {
        try {
            completion.complete(req, res, auth.authenticate(AuthMethod.from(method), req, Map.of()));
            return null;
        } catch (AuthenticationFailedException e) {
            e.responseHeaders().forEach(res::setHeader);
            res.setStatus(HttpStatus.UNAUTHORIZED.value());
            return render(model, e.responseHeaders().containsKey("WWW-Authenticate")
                    ? "Your browser did not complete single sign-on." : "Sign in failed: " + e.getMessage());
        }
    }

    private String render(Model model, String error) {
        model.addAttribute("providers", registry.active().stream().map(p -> new ProviderView(p.method().id(),
                p.displayName(), p.loginPath(), p.usesCredentialForm())).toList());
        model.addAttribute("hasForm", registry.active().stream().anyMatch(AuthProvider::usesCredentialForm));
        model.addAttribute("error", error);
        return "login";
    }

    public record ProviderView(String id, String displayName, String loginPath, boolean form) {
    }
}
