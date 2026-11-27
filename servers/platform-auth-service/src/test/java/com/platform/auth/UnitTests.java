package com.platform.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.platform.auth.core.AuthMethod;
import com.platform.auth.core.AuthResult;
import com.platform.auth.core.ClientAppService;
import com.platform.auth.jwt.JwtProperties;
import com.platform.auth.jwt.JwtService;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class UnitTests {

    @Test
    void localPathRules() {
        assertTrue(ClientAppService.isLocalPath("/admin?x=1"));
        assertFalse(ClientAppService.isLocalPath("//evil.com"));
        assertFalse(ClientAppService.isLocalPath("/\\evil.com"));
        assertFalse(ClientAppService.isLocalPath("https://evil.com"));
        assertFalse(ClientAppService.isLocalPath("/ok\r\nSet-Cookie: x=y"));
        assertFalse(ClientAppService.isLocalPath(null));
    }

    private JwtService service(JwtProperties p) throws Exception {
        JwtService s = new JwtService(p);
        var init = JwtService.class.getDeclaredMethod("init");
        init.setAccessible(true);
        init.invoke(s);
        return s;
    }

    @Test
    void jwtRoundTripAndTamperingForBothAlgorithms() throws Exception {
        for (String alg : new String[]{"RS256", "HS256"}) {
            JwtProperties p = new JwtProperties();
            p.setAlgorithm(alg);
            p.setSecret("0123456789abcdef0123456789abcdef");
            JwtService s = service(p);
            var token = s.issue(new AuthResult("bob", Set.of("USER"), Map.of("idp", "x", "sub", "attacker"), AuthMethod.JAAS), "app");
            var claims = s.validate(token.token()).orElseThrow();
            assertEquals("bob", claims.getSubject(), "provider attributes must not override reserved claims");
            assertEquals("x", claims.getClaim("idp"));
            assertTrue(s.validate(token.token() + "x").isEmpty());
        }
    }

    @Test
    void expiredAndWrongIssuerTokensAreRejected() throws Exception {
        JwtProperties p = new JwtProperties();
        p.setTtl(Duration.ofSeconds(-5));
        JwtService expired = service(p);
        assertTrue(expired.validate(expired.issue(new AuthResult("a", Set.of(), Map.of(), AuthMethod.JAAS), null).token()).isEmpty());

        JwtProperties other = new JwtProperties();
        other.setIssuer("someone-else");
        JwtService foreign = service(other);
        assertTrue(service(new JwtProperties()).validate(foreign.issue(new AuthResult("a", Set.of(), Map.of(), AuthMethod.JAAS), null).token()).isEmpty());
    }

    @Test
    void hs256RequiresLongSecret() {
        JwtProperties p = new JwtProperties();
        p.setAlgorithm("HS256");
        p.setSecret("short");
        assertThrows(Exception.class, () -> service(p));
    }
}
