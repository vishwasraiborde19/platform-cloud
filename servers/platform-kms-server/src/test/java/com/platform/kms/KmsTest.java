package com.platform.kms;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.platform.kms.audit.Audit;
import com.platform.kms.config.KmsProperties;
import com.platform.kms.crypto.CryptoService;
import com.platform.kms.crypto.MasterKeyProvider;
import com.platform.kms.keys.KeyService;
import com.platform.kms.keys.KmsException;
import com.platform.kms.store.FileKeyStore;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

class KmsTest {

    static final String M1 = Base64.getEncoder().encodeToString(new byte[32]);
    static final String M2 = Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

    static KmsProperties props(Path dir, String active) {
        KmsProperties p = new KmsProperties();
        p.setStorePath(dir.resolve("ks.json").toString());
        p.getMaster().setActive(active);
        p.getMaster().getKeys().put("m1", M1);
        p.getMaster().getKeys().put("m2", M2);
        return p;
    }

    static KeyService keyService(KmsProperties p) {
        return new KeyService(new FileKeyStore(p), new MasterKeyProvider(p), p, new Audit());
    }

    static byte[] b(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void roundTripAndContextBinding(@TempDir Path dir) {
        KeyService ks = keyService(props(dir, "m1"));
        CryptoService c = new CryptoService(ks, new Audit());
        ks.create("k", null, null);
        var enc = c.encrypt("k", b("secret"), Map.of("tenant", "a"));
        assertArrayEquals(b("secret"), c.decrypt(enc.ciphertext(), Map.of("tenant", "a"), null).plaintext());
        assertThrows(KmsException.class, () -> c.decrypt(enc.ciphertext(), Map.of("tenant", "b"), null));
        assertThrows(KmsException.class, () -> c.decrypt(enc.ciphertext(), null, null));
        String tampered = enc.ciphertext().substring(0, enc.ciphertext().length() - 2) + "AA";
        assertThrows(KmsException.class, () -> c.decrypt(tampered, Map.of("tenant", "a"), null));
    }

    @Test
    void rotationKeepsOldDataReadableAndReencryptMovesIt(@TempDir Path dir) {
        KeyService ks = keyService(props(dir, "m1"));
        CryptoService c = new CryptoService(ks, new Audit());
        ks.create("k", null, null);
        var v1 = c.encrypt("k", b("data"), null);
        assertEquals(1, v1.keyVersion());
        ks.rotate("k");
        var v2 = c.encrypt("k", b("data"), null);
        assertEquals(2, v2.keyVersion());
        assertArrayEquals(b("data"), c.decrypt(v1.ciphertext(), null, null).plaintext());
        var moved = c.reencrypt(v1.ciphertext(), null, null);
        assertEquals(2, moved.keyVersion());
        ks.destroyVersion("k", 1);
        assertThrows(KmsException.class, () -> c.decrypt(v1.ciphertext(), null, null));
        assertArrayEquals(b("data"), c.decrypt(moved.ciphertext(), null, null).plaintext());
        assertThrows(KmsException.class, () -> ks.destroyVersion("k", 2));
    }

    @Test
    void disabledKeyRefusesAndStatePersistsAcrossRestart(@TempDir Path dir) {
        KmsProperties p = props(dir, "m1");
        KeyService ks = keyService(p);
        CryptoService c = new CryptoService(ks, new Audit());
        ks.create("k", null, 30);
        String ct = c.encrypt("k", b("x"), null).ciphertext();
        ks.setEnabled("k", false);
        assertThrows(KmsException.class, () -> c.decrypt(ct, null, null));
        ks.setEnabled("k", true);

        KeyService restarted = keyService(p); // reload from disk
        CryptoService c2 = new CryptoService(restarted, new Audit());
        assertArrayEquals(b("x"), c2.decrypt(ct, null, null).plaintext());
        assertEquals(30, restarted.get("k").rotationDays());
    }

    @Test
    void autoRotationAndScheduledDeletion(@TempDir Path dir) {
        KeyService ks = keyService(props(dir, "m1"));
        ks.create("auto", null, 1);
        ks.maintenance();
        assertEquals(1, ks.get("auto").currentVersion()); // not due yet
        ks.scheduleDeletion("auto", 0);
        ks.maintenance();
        assertEquals("DELETED", ks.get("auto").state().name());
        assertThrows(KmsException.class, () -> ks.forEncrypt("auto"));
    }

    @Test
    void masterKeyRotationRewrapsMaterial(@TempDir Path dir) {
        KmsProperties p = props(dir, "m1");
        KeyService ks = keyService(p);
        CryptoService c = new CryptoService(ks, new Audit());
        ks.create("k", null, null);
        String ct = c.encrypt("k", b("keep"), null).ciphertext();

        p.getMaster().setActive("m2");
        KeyService ks2 = keyService(p);
        assertEquals("m1", ks2.get("k").versions().get(0).masterKeyId());
        assertEquals(1, ks2.rewrapUnderActiveMaster());
        assertEquals("m2", ks2.get("k").versions().get(0).masterKeyId());
        assertArrayEquals(b("keep"), new CryptoService(ks2, new Audit()).decrypt(ct, null, null).plaintext());

        // m1 can now be retired: only m2 configured
        p.getMaster().getKeys().remove("m1");
        assertDoesNotThrow(() -> keyService(p));
    }

    @Test
    void startupFailsWithoutMasterKey(@TempDir Path dir) {
        KmsProperties p = new KmsProperties();
        p.setStorePath(dir.resolve("ks.json").toString());
        assertThrows(IllegalStateException.class, () -> new MasterKeyProvider(p));
    }

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    @ActiveProfiles("dev")
    class Api {
        @DynamicPropertySource
        static void store(DynamicPropertyRegistry r) {
            r.add("platform.kms.store-path", () -> {
                try {
                    return java.nio.file.Files.createTempDirectory("kms").resolve("ks.json").toString();
                } catch (java.io.IOException e) {
                    throw new RuntimeException(e);
                }
            });
        }

        @Autowired MockMvc mvc;

        @Test
        void rolesAndKeyAllowList() throws Exception {
            mvc.perform(get("/api/v1/keys")).andExpect(status().isUnauthorized());
            mvc.perform(post("/api/v1/keys").with(httpBasic("kms-admin", "admin123"))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"app-orders\",\"rotationDays\":90}"))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.currentVersion").value(1));
            mvc.perform(post("/api/v1/keys").with(httpBasic("kms-admin", "admin123"))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"other\"}")).andExpect(status().isCreated());
            // admin cannot encrypt, user cannot administer
            mvc.perform(post("/api/v1/crypto/encrypt").with(httpBasic("kms-admin", "admin123"))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"key\":\"app-orders\",\"plaintext\":\"aGk=\"}"))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/v1/keys").with(httpBasic("demo-app", "demo-secret"))).andExpect(status().isForbidden());
            // allow-list: app-* only
            mvc.perform(post("/api/v1/crypto/encrypt").with(httpBasic("demo-app", "demo-secret"))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"key\":\"other\",\"plaintext\":\"aGk=\"}"))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/v1/crypto/encrypt").with(httpBasic("demo-app", "demo-secret"))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"key\":\"app-orders\",\"plaintext\":\"aGk=\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.ciphertext").exists());
        }
    }
}
