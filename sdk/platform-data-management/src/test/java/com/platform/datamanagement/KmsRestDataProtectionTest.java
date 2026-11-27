package com.platform.datamanagement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KmsRestDataProtectionTest {

    private MockRestServiceServer server;
    private DataProtection protection;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://kms");
        server = MockRestServiceServer.bindTo(builder).build();
        protection = new KmsRestDataProtection(builder.build());
    }

    private static String b64(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes());
    }

    @Test
    void encryptSendsBase64PlaintextAndReturnsTheCiphertext() {
        server.expect(requestTo("http://kms/api/v1/crypto/encrypt"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.key").value("app-orders"))
                .andExpect(jsonPath("$.plaintext").value(b64("hello")))
                .andExpect(jsonPath("$.context.tenant").value("t1"))
                .andRespond(withSuccess("{\"ciphertext\":\"kms:1:app-orders:1:abc\",\"keyName\":\"app-orders\",\"keyVersion\":1}",
                        MediaType.APPLICATION_JSON));

        String ct = protection.encryptText("app-orders", "hello", Map.of("tenant", "t1"));

        assertThat(ct).isEqualTo("kms:1:app-orders:1:abc");
        server.verify();
    }

    @Test
    void decryptReturnsThePlaintextBytes() {
        server.expect(requestTo("http://kms/api/v1/crypto/decrypt"))
                .andExpect(jsonPath("$.ciphertext").value("kms:1:k:1:abc"))
                .andRespond(withSuccess("{\"plaintext\":\"" + b64("hello") + "\",\"key\":\"k\",\"keyVersion\":1}",
                        MediaType.APPLICATION_JSON));

        assertThat(protection.decryptText("kms:1:k:1:abc")).isEqualTo("hello");
    }

    @Test
    void reencryptSendsBothContexts() {
        server.expect(requestTo("http://kms/api/v1/crypto/reencrypt"))
                .andExpect(jsonPath("$.context.a").value("1"))
                .andExpect(jsonPath("$.newContext.a").value("2"))
                .andRespond(withSuccess("{\"ciphertext\":\"kms:1:k:2:new\"}", MediaType.APPLICATION_JSON));

        assertThat(protection.reencrypt("kms:1:k:1:old", Map.of("a", "1"), Map.of("a", "2")))
                .isEqualTo("kms:1:k:2:new");
    }

    @Test
    void dataKeyReturnsPlaintextKeyAndWrappedCopy() {
        server.expect(requestTo("http://kms/api/v1/crypto/data-key"))
                .andExpect(jsonPath("$.returnPlaintext").value(true))
                .andRespond(withSuccess("{\"keyName\":\"k\",\"keyVersion\":3,\"plaintext\":\"" + b64("0123456789abcdef")
                        + "\",\"ciphertext\":\"kms:1:k:3:wrapped\"}", MediaType.APPLICATION_JSON));

        DataKey key = protection.dataKey("k", null);

        assertThat(new String(key.plaintext())).isEqualTo("0123456789abcdef");
        assertThat(key.wrapped()).isEqualTo("kms:1:k:3:wrapped");
        assertThat(key.keyVersion()).isEqualTo(3);
    }

    @Test
    void serverErrorsBecomeExceptionsWithTheServerMessage() {
        server.expect(requestTo("http://kms/api/v1/crypto/encrypt"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":\"Client is not allowed to use key x\"}"));

        assertThatThrownBy(() -> protection.encryptText("x", "hi"))
                .isInstanceOfSatisfying(DataProtectionException.class, e -> {
                    assertThat(e.status()).isEqualTo(403);
                    assertThat(e.getMessage()).contains("not allowed");
                });
    }

    @Test
    void autoConfigurationNeedsTheUrl() {
        var runner = new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(DataManagementAutoConfiguration.class));

        runner.run(ctx -> assertThat(ctx).doesNotHaveBean(DataProtection.class));
        runner.withPropertyValues("platform.data-management.kms.url=http://localhost:9300",
                        "platform.data-management.kms.client-id=app", "platform.data-management.kms.client-secret=s")
                .run(ctx -> assertThat(ctx).hasSingleBean(DataProtection.class));
    }
}
