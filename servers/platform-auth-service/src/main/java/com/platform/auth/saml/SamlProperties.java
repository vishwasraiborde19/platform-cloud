package com.platform.auth.saml;

import java.util.LinkedHashMap;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** SAML 2.0 service-provider settings (config/auth/saml.yml): one entry per identity provider. */
@Getter
@Setter
@ConfigurationProperties(prefix = "platform.auth.saml")
public class SamlProperties {
    private boolean enabled = false;
    private Map<String, Idp> idps = new LinkedHashMap<>();

    @Getter
    @Setter
    public static class Idp {
        private String displayName;
        /** IdP metadata URL or classpath:/file: location. */
        private String metadataLocation;
        /** Override this SP's entity id; default is {baseUrl}/saml2/service-provider-metadata/{registrationId}. */
        private String entityId;
        /** Assertion attribute holding roles; absent means no roles come from the IdP. */
        private String roleAttribute;
    }
}
