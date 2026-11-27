package com.platform.auth.jaas;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** JAAS settings (config/auth/jaas.yml): the LoginModule stack is entirely configuration. */
@Getter
@Setter
@ConfigurationProperties(prefix = "platform.auth.jaas")
public class JaasProperties {
    private boolean enabled = false;
    /** Name handed to LoginContext. */
    private String appName = "platform";
    private List<Module> modules = new ArrayList<>();
    /** Extra Principal classes (FQCN) whose names are treated as roles, e.g. a directory module's group principal. */
    private List<String> rolePrincipalClasses = new ArrayList<>();

    @Getter
    @Setter
    public static class Module {
        private String className;
        /** REQUIRED | REQUISITE | SUFFICIENT | OPTIONAL */
        private String flag = "REQUIRED";
        /** Passed verbatim to LoginModule.initialize. Use bracket keys in YAML for dotted names. */
        private Map<String, String> options = new HashMap<>();
    }
}
