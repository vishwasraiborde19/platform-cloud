package com.platform.auth.web;

import com.platform.auth.core.AuthMethod;
import com.platform.auth.core.AuthProvider;
import com.platform.auth.core.ClientAppService;
import com.platform.auth.core.ProviderRegistry;
import com.platform.auth.jwt.JwtService;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Admin screen. Restricted to ROLE_PLATFORM_ADMIN in SecurityConfig. */
@Controller
@RequestMapping("/admin")
public class AdminController {

    private final ProviderRegistry registry;
    private final ClientAppService apps;
    private final JwtService jwt;

    public AdminController(ProviderRegistry registry, ClientAppService apps, JwtService jwt) {
        this.registry = registry;
        this.apps = apps;
        this.jwt = jwt;
    }

    @GetMapping
    public String index(Model model) {
        List<Row> rows = registry.all().stream().map(p -> new Row(p.method().id(), p.displayName(),
                p.isConfiguredEnabled(), registry.isActive(p), p.describe())).toList();
        model.addAttribute("providers", rows);
        model.addAttribute("missing", java.util.Arrays.stream(AuthMethod.values())
                .filter(m -> registry.find(m).isEmpty()).map(AuthMethod::id).toList());
        // Client secrets are never put in the model.
        model.addAttribute("apps", apps.all().stream().map(a -> new AppRow(a.getClientId(), a.getName(), a.isEnabled(),
                a.getRedirectUris(), a.getAllowedMethods())).toList());
        model.addAttribute("jwt", jwt.describe());
        return "admin/index";
    }

    @PostMapping("/providers/{method}")
    public String toggle(@PathVariable String method, @RequestParam boolean active, RedirectAttributes ra) {
        try {
            registry.setActive(AuthMethod.from(method), active);
            ra.addFlashAttribute("message", method + (active ? " enabled" : " disabled"));
        } catch (RuntimeException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin";
    }

    public record Row(String id, String name, boolean configured, boolean active, Map<String, Object> config) {
    }

    public record AppRow(String clientId, String name, boolean enabled, List<String> redirectUris, java.util.Set<String> methods) {
    }
}
