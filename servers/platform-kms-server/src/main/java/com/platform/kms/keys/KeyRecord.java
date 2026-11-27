package com.platform.kms.keys;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/** Persistent form of a key. Contains only wrapped material. */
@Data
public class KeyRecord {
    private String name;
    private String description;
    private KeyState state = KeyState.ENABLED;
    private Instant createdAt;
    private Instant lastRotatedAt;
    /** Auto-rotate every N days; null/0 = manual rotation only. */
    private Integer rotationDays;
    private Instant deletionDate;
    private int currentVersion;
    private List<Version> versions = new ArrayList<>();

    @Data
    public static class Version {
        private int version;
        private VersionState state;
        private Instant createdAt;
        private String masterKeyId;
        private String wrapped;
    }

    public Version version(int v) {
        return versions.stream().filter(x -> x.getVersion() == v).findFirst().orElse(null);
    }
}
