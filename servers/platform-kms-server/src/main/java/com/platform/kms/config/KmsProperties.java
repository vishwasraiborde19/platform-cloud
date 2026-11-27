package com.platform.kms.config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "platform.kms")
public class KmsProperties {

    /** Where the (wrapped) key store lives. Back this path up and mount it on a persistent volume. */
    private String storePath = "./data/keystore.json";

    /** How often rotation policies and scheduled deletions are evaluated. */
    private Duration maintenanceInterval = Duration.ofHours(1);

    /** Default waiting period before a key scheduled for deletion is destroyed. */
    private int deletionWaitDays = 7;

    private Master master = new Master();
    private List<Client> clients = new ArrayList<>();

    @Data
    public static class Master {
        /** Id of the master key used to wrap newly written key material. */
        private String active;
        /** id -> base64 of 32 random bytes. Supply via environment/secret store, never commit real values. */
        private Map<String, String> keys = new LinkedHashMap<>();
    }

    @Data
    public static class Client {
        private String id;
        /** Password-encoder format, e.g. {bcrypt}... (production) or {noop}... (dev only). */
        private String secret;
        /** KEY_ADMIN (manage keys / rotation) and/or KEY_USER (encrypt/decrypt/data keys). */
        private List<String> roles = new ArrayList<>();
        /** Key names this client may use for crypto operations; "*" = all, "prefix*" = prefix match. */
        private List<String> allowedKeys = new ArrayList<>(List.of("*"));
    }
}
