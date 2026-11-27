package com.platform.auth.kerberos;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Kerberos / SPNEGO settings (config/auth/kerberos.yml). */
@Getter
@Setter
@ConfigurationProperties(prefix = "platform.auth.kerberos")
public class KerberosProperties {
    private boolean enabled = false;
    /** Service principal for this host, e.g. HTTP/auth.example.com@EXAMPLE.COM */
    private String servicePrincipal;
    /** Path to the keytab holding the service principal's key. */
    private String keytabPath;
    /** Optional krb5.conf; sets java.security.krb5.conf for the JVM. */
    private String krb5Conf;
    private boolean debug = false;
    /** Turn alice@EXAMPLE.COM into alice. */
    private boolean stripRealm = true;
    private Set<String> defaultRoles = new HashSet<>();
    private Map<String, Set<String>> principalRoles = new HashMap<>();
}
