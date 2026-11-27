package com.platform.kms.store;

import com.platform.kms.keys.KeyRecord;
import java.util.Map;

/** Persistence SPI. Implementations must persist atomically; swap in a database-backed one for multi-instance use. */
public interface KeyStore {
    Map<String, KeyRecord> loadAll();

    void saveAll(Map<String, KeyRecord> keys);
}
