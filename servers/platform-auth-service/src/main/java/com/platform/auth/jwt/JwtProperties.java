package com.platform.auth.jwt;

import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;

/** JWT issuing/validation settings (config/auth/jwt.yml). */
@Getter
@Setter
@ConfigurationProperties(prefix = "platform.auth.jwt")
public class JwtProperties {
    private String issuer = "platform-auth-service";
    private Duration ttl = Duration.ofMinutes(15);
    /** HS256 (shared secret) or RS256 (key pair, published via JWKS). */
    private String algorithm = "RS256";
    /** HS256 only; at least 32 bytes. Supply via environment/secret store, never commit a real value. */
    private String secret;
    /** RS256 only. PKCS#8 PEM. If absent an ephemeral key pair is generated at startup (dev only). */
    private Resource privateKey;
    /** RS256 only. X.509 SubjectPublicKeyInfo PEM. */
    private Resource publicKey;
    private String keyId = "platform-auth-1";
}
