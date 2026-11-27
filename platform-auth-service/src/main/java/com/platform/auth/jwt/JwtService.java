package com.platform.auth.jwt;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.platform.auth.core.AuthResult;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.text.ParseException;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

/** Issues and validates platform JWTs. All authentication models end up here after a successful login. */
@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);

    /** Claims set by the service itself; provider-supplied attributes may not override them. */
    private static final java.util.Set<String> RESERVED =
            java.util.Set.of("iss", "sub", "aud", "exp", "nbf", "iat", "jti", "roles", "amr");

    private final JwtProperties props;
    private JWSAlgorithm alg;
    private JWSSigner signer;
    private JWSVerifier verifier;
    private RSAKey publicJwk; // RS256 only

    public JwtService(JwtProperties props) {
        this.props = props;
    }

    @PostConstruct
    void init() throws Exception {
        if ("HS256".equalsIgnoreCase(props.getAlgorithm())) {
            byte[] secret = props.getSecret() == null ? new byte[0] : props.getSecret().getBytes(StandardCharsets.UTF_8);
            if (secret.length < 32) {
                throw new IllegalStateException("platform.auth.jwt.secret must be at least 32 bytes for HS256");
            }
            alg = JWSAlgorithm.HS256;
            signer = new MACSigner(secret);
            verifier = new MACVerifier(secret);
        } else if ("RS256".equalsIgnoreCase(props.getAlgorithm())) {
            alg = JWSAlgorithm.RS256;
            RSAPrivateKey priv;
            RSAPublicKey pub;
            if (props.getPrivateKey() != null && props.getPublicKey() != null) {
                priv = (RSAPrivateKey) KeyFactory.getInstance("RSA")
                        .generatePrivate(new PKCS8EncodedKeySpec(readPem(props.getPrivateKey())));
                pub = (RSAPublicKey) KeyFactory.getInstance("RSA")
                        .generatePublic(new X509EncodedKeySpec(readPem(props.getPublicKey())));
            } else {
                log.warn("No RS256 key pair configured - generating an ephemeral one. Tokens will not survive a restart.");
                KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
                gen.initialize(2048);
                KeyPair kp = gen.generateKeyPair();
                priv = (RSAPrivateKey) kp.getPrivate();
                pub = (RSAPublicKey) kp.getPublic();
            }
            signer = new RSASSASigner(priv);
            verifier = new RSASSAVerifier(pub);
            publicJwk = new RSAKey.Builder(pub).keyID(props.getKeyId()).build();
        } else {
            throw new IllegalStateException("Unsupported platform.auth.jwt.algorithm: " + props.getAlgorithm());
        }
    }

    public IssuedToken issue(AuthResult result, String audience) {
        Instant now = Instant.now();
        Instant exp = now.plus(props.getTtl());
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .issuer(props.getIssuer())
                .subject(result.principal())
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(exp))
                .claim("roles", List.copyOf(result.roles()))
                .claim("amr", result.method().id());
        if (audience != null) claims.audience(audience);
        result.attributes().forEach((k, v) -> {
            if (!RESERVED.contains(k)) claims.claim(k, v);
        });
        try {
            JWSHeader header = new JWSHeader.Builder(alg).keyID(props.getKeyId()).build();
            SignedJWT jwt = new SignedJWT(header, claims.build());
            jwt.sign(signer);
            return new IssuedToken(jwt.serialize(), exp);
        } catch (JOSEException e) {
            throw new IllegalStateException("Unable to sign JWT", e);
        }
    }

    /** @return the claims when the token has a valid signature, issuer and is unexpired; empty otherwise */
    public Optional<JWTClaimsSet> validate(String token) {
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!alg.equals(jwt.getHeader().getAlgorithm()) || !jwt.verify(verifier)) return Optional.empty();
            JWTClaimsSet c = jwt.getJWTClaimsSet();
            if (!props.getIssuer().equals(c.getIssuer())) return Optional.empty();
            if (c.getExpirationTime() == null || c.getExpirationTime().before(new Date())) return Optional.empty();
            return Optional.of(c);
        } catch (ParseException | JOSEException e) {
            return Optional.empty();
        }
    }

    /** Public keys for relying applications; empty for HS256 (symmetric keys are never published). */
    public Map<String, Object> jwks() {
        return publicJwk == null ? new JWKSet().toJSONObject() : new JWKSet(publicJwk).toJSONObject();
    }

    public Map<String, Object> describe() {
        return Map.of("issuer", props.getIssuer(), "algorithm", props.getAlgorithm(), "ttl", props.getTtl().toString(),
                "keyId", props.getKeyId(), "secret", props.getSecret() == null ? "(not set)" : "****");
    }

    private static byte[] readPem(Resource r) throws IOException {
        String pem = new String(r.getInputStream().readAllBytes(), StandardCharsets.UTF_8)
                .replaceAll("-----(BEGIN|END)[A-Z ]+-----", "").replaceAll("\\s", "");
        return Base64.getDecoder().decode(pem);
    }

    public record IssuedToken(String token, Instant expiresAt) {
    }
}
