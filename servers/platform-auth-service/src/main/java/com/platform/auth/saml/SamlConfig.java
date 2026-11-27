package com.platform.auth.saml;

import com.platform.auth.core.AuthMethod;
import com.platform.auth.core.AuthResult;
import com.platform.auth.core.ProviderRegistry;
import com.platform.auth.core.SecurityContributor;
import com.platform.auth.web.LoginCompletion;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.saml2.provider.service.authentication.Saml2AuthenticatedPrincipal;
import org.springframework.security.saml2.provider.service.registration.InMemoryRelyingPartyRegistrationRepository;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistration;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistrationRepository;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistrations;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

/** Wires saml2Login into the shared filter chain, only when platform.auth.saml.enabled=true. */
@Configuration
@ConditionalOnProperty(prefix = "platform.auth.saml", name = "enabled", havingValue = "true")
public class SamlConfig {

    @Bean
    RelyingPartyRegistrationRepository relyingPartyRegistrationRepository(SamlProperties props) {
        if (props.getIdps().isEmpty()) {
            throw new IllegalStateException("platform.auth.saml.enabled=true but no idps are configured");
        }
        var registrations = props.getIdps().entrySet().stream().map(e -> {
            var b = RelyingPartyRegistrations.fromMetadataLocation(e.getValue().getMetadataLocation())
                    .registrationId(e.getKey());
            if (e.getValue().getEntityId() != null) b.entityId(e.getValue().getEntityId());
            return b.build();
        }).toArray(RelyingPartyRegistration[]::new);
        return new InMemoryRelyingPartyRegistrationRepository(registrations);
    }

    @Bean
    SecurityContributor samlContributor(RelyingPartyRegistrationRepository repo, SamlProperties props,
                                        ProviderRegistry registry, LoginCompletion completion) {
        AuthenticationSuccessHandler onSuccess = (req, res, authentication) -> {
            // The admin may have switched SAML off at runtime after the filter was wired.
            if (!registry.find(AuthMethod.SAML).map(registry::isActive).orElse(false)) {
                res.sendError(HttpStatus.FORBIDDEN.value(), "SAML sign-in is disabled");
                return;
            }
            var principal = (Saml2AuthenticatedPrincipal) authentication.getPrincipal();
            SamlProperties.Idp idp = props.getIdps().get(principal.getRelyingPartyRegistrationId());
            Set<String> roles = new HashSet<>();
            if (idp != null && idp.getRoleAttribute() != null) {
                java.util.List<Object> values = principal.getAttribute(idp.getRoleAttribute());
                if (values != null) values.forEach(v -> roles.add(v.toString()));
            }
            Map<String, Object> attrs = new LinkedHashMap<>();
            attrs.put("idp", principal.getRelyingPartyRegistrationId());
            completion.complete(req, res, new AuthResult(principal.getName(), roles, attrs, AuthMethod.SAML));
        };
        return http -> http.saml2Login(s -> s.relyingPartyRegistrationRepository(repo).loginPage("/login")
                .successHandler(onSuccess));
    }
}
