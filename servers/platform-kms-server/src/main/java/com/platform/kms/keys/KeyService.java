package com.platform.kms.keys;

import com.platform.kms.audit.Audit;
import com.platform.kms.config.KmsProperties;
import com.platform.kms.crypto.MasterKeyProvider;
import com.platform.kms.store.KeyStore;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Key lifecycle: create, rotate (manual + policy driven), enable/disable, scheduled deletion, version destruction and
 * master-key re-wrapping. All mutations are serialised and persisted atomically; if persisting fails the in-memory
 * state is reloaded from the store so a version that was never saved can never be used to encrypt data.
 */
@Service
public class KeyService {

    private static final Logger log = LoggerFactory.getLogger(KeyService.class);
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_.-]{1,64}");
    private static final SecureRandom RNG = new SecureRandom();

    public record VersionView(int version, VersionState state, Instant createdAt, String masterKeyId) {}

    public record KeyView(String name, String description, KeyState state, Instant createdAt, Instant lastRotatedAt,
                          Integer rotationDays, Instant nextRotationAt, Instant deletionDate, int currentVersion,
                          List<VersionView> versions) {}

    private final KeyStore store;
    private final MasterKeyProvider master;
    private final KmsProperties props;
    private final Audit audit;
    private Map<String, KeyRecord> keys;
    /** Unwrapped key material, keyed by "name:version". Never logged or serialised. */
    private final Map<String, byte[]> material = new ConcurrentHashMap<>();

    public KeyService(KeyStore store, MasterKeyProvider master, KmsProperties props, Audit audit) {
        this.store = store;
        this.master = master;
        this.props = props;
        this.audit = audit;
        this.keys = store.loadAll();
        // Fail fast if a stored key cannot be unwrapped (wrong/missing master key).
        keys.values().forEach(k -> k.getVersions().stream()
                .filter(v -> v.getState() != VersionState.DESTROYED)
                .forEach(v -> unwrap(k, v)));
    }

    // ---- queries ---------------------------------------------------------------------------------------------

    public synchronized List<KeyView> list() {
        return keys.values().stream().map(this::view).toList();
    }

    public synchronized KeyView get(String name) {
        return view(require(name));
    }

    // ---- lifecycle -------------------------------------------------------------------------------------------

    public synchronized KeyView create(String name, String description, Integer rotationDays) {
        if (name == null || !NAME.matcher(name).matches()) {
            throw new KmsException(HttpStatus.BAD_REQUEST, "Key name must match " + NAME.pattern());
        }
        if (keys.containsKey(name)) {
            throw new KmsException(HttpStatus.CONFLICT, "Key '" + name + "' already exists");
        }
        checkRotationDays(rotationDays);
        KeyRecord k = new KeyRecord();
        k.setName(name);
        k.setDescription(description);
        k.setCreatedAt(Instant.now());
        k.setLastRotatedAt(k.getCreatedAt());
        k.setRotationDays(rotationDays);
        addVersion(k);
        keys.put(name, k);
        commit();
        audit.log("create-key", name, "version=1");
        return view(k);
    }

    public synchronized KeyView rotate(String name) {
        KeyRecord k = requireActive(name);
        rotateInternal(k);
        commit();
        audit.log("rotate-key", name, "version=" + k.getCurrentVersion());
        return view(k);
    }

    public synchronized KeyView setEnabled(String name, boolean enabled) {
        KeyRecord k = require(name);
        if (k.getState() == KeyState.DELETED) {
            throw new KmsException(HttpStatus.CONFLICT, "Key '" + name + "' has been deleted");
        }
        if (enabled && k.getState() == KeyState.PENDING_DELETION) {
            throw new KmsException(HttpStatus.CONFLICT, "Key is pending deletion; cancel deletion first");
        }
        k.setState(enabled ? KeyState.ENABLED : KeyState.DISABLED);
        commit();
        audit.log(enabled ? "enable-key" : "disable-key", name, "");
        return view(k);
    }

    public synchronized KeyView setRotationPolicy(String name, Integer days) {
        KeyRecord k = requireActive(name);
        checkRotationDays(days);
        k.setRotationDays(days);
        commit();
        audit.log("set-rotation", name, "days=" + days);
        return view(k);
    }

    public synchronized KeyView scheduleDeletion(String name, Integer waitDays) {
        KeyRecord k = require(name);
        if (k.getState() == KeyState.DELETED) {
            throw new KmsException(HttpStatus.CONFLICT, "Key '" + name + "' is already deleted");
        }
        int days = waitDays == null ? props.getDeletionWaitDays() : waitDays;
        if (days < 0 || days > 365) {
            throw new KmsException(HttpStatus.BAD_REQUEST, "waitDays must be between 0 and 365");
        }
        k.setState(KeyState.PENDING_DELETION);
        k.setDeletionDate(Instant.now().plus(Duration.ofDays(days)));
        commit();
        audit.log("schedule-deletion", name, "at=" + k.getDeletionDate());
        return view(k);
    }

    public synchronized KeyView cancelDeletion(String name) {
        KeyRecord k = require(name);
        if (k.getState() != KeyState.PENDING_DELETION) {
            throw new KmsException(HttpStatus.CONFLICT, "Key is not pending deletion");
        }
        k.setState(KeyState.DISABLED);
        k.setDeletionDate(null);
        commit();
        audit.log("cancel-deletion", name, "key left DISABLED; enable it explicitly");
        return view(k);
    }

    /** Irreversibly wipes one superseded version. Data encrypted under it can no longer be decrypted. */
    public synchronized KeyView destroyVersion(String name, int version) {
        KeyRecord k = require(name);
        KeyRecord.Version v = k.version(version);
        if (v == null) {
            throw new KmsException(HttpStatus.NOT_FOUND, "No version " + version + " of key '" + name + "'");
        }
        if (v.getState() == VersionState.CURRENT) {
            throw new KmsException(HttpStatus.CONFLICT, "Cannot destroy the current version; rotate first");
        }
        wipe(k, v);
        commit();
        audit.log("destroy-version", name, "version=" + version);
        return view(k);
    }

    /** Re-wraps every stored key version under the active master key (run after introducing a new master key). */
    public synchronized int rewrapUnderActiveMaster() {
        int n = 0;
        for (KeyRecord k : keys.values()) {
            for (KeyRecord.Version v : k.getVersions()) {
                if (v.getState() == VersionState.DESTROYED || master.activeId().equals(v.getMasterKeyId())) {
                    continue;
                }
                byte[] raw = unwrap(k, v);
                MasterKeyProvider.Wrapped w = master.wrap(raw, aad(k.getName(), v.getVersion()));
                v.setMasterKeyId(w.masterKeyId());
                v.setWrapped(w.blob());
                n++;
            }
        }
        if (n > 0) {
            commit();
        }
        audit.log("rewrap-master", "*", "versions=" + n + " active=" + master.activeId());
        return n;
    }

    public synchronized Map<String, Object> masterStatus() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("activeMasterKeyId", master.activeId());
        out.put("configuredMasterKeyIds", master.ids());
        Map<String, Integer> usage = new LinkedHashMap<>();
        keys.values().forEach(k -> k.getVersions().stream().filter(v -> v.getState() != VersionState.DESTROYED)
                .forEach(v -> usage.merge(v.getMasterKeyId(), 1, Integer::sum)));
        out.put("versionsPerMasterKey", usage);
        return out;
    }

    // ---- crypto-facing access ---------------------------------------------------------------------------------

    public record Material(int version, byte[] key) {}

    /** Current version of an ENABLED key, for encryption. */
    public synchronized Material forEncrypt(String name) {
        KeyRecord k = requireUsable(name);
        return new Material(k.getCurrentVersion(), materialFor(k, k.version(k.getCurrentVersion())));
    }

    /** A specific version of an ENABLED key, for decryption. */
    public synchronized Material forDecrypt(String name, int version) {
        KeyRecord k = requireUsable(name);
        KeyRecord.Version v = k.version(version);
        if (v == null || v.getState() == VersionState.DESTROYED) {
            throw new KmsException(HttpStatus.BAD_REQUEST, "Key version is unavailable");
        }
        return new Material(version, materialFor(k, v));
    }

    // ---- maintenance -----------------------------------------------------------------------------------------

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "${platform.kms.maintenance-interval:PT1H}")
    public synchronized void maintenance() {
        Instant now = Instant.now();
        boolean changed = false;
        for (KeyRecord k : new ArrayList<>(keys.values())) {
            if (k.getState() == KeyState.ENABLED && k.getRotationDays() != null && k.getRotationDays() > 0
                    && !k.getLastRotatedAt().plus(Duration.ofDays(k.getRotationDays())).isAfter(now)) {
                rotateInternal(k);
                changed = true;
                audit.log("auto-rotate", k.getName(), "version=" + k.getCurrentVersion());
            }
            if (k.getState() == KeyState.PENDING_DELETION && k.getDeletionDate() != null
                    && !k.getDeletionDate().isAfter(now)) {
                k.getVersions().forEach(v -> wipe(k, v));
                k.setState(KeyState.DELETED);
                changed = true;
                audit.log("delete-key", k.getName(), "material destroyed");
            }
        }
        if (changed) {
            commit();
        }
    }

    // ---- internals -------------------------------------------------------------------------------------------

    private void rotateInternal(KeyRecord k) {
        KeyRecord.Version cur = k.version(k.getCurrentVersion());
        if (cur != null) {
            cur.setState(VersionState.DECRYPT_ONLY);
        }
        addVersion(k);
        k.setLastRotatedAt(Instant.now());
    }

    private void addVersion(KeyRecord k) {
        byte[] raw = new byte[32];
        RNG.nextBytes(raw);
        int next = k.getVersions().stream().mapToInt(KeyRecord.Version::getVersion).max().orElse(0) + 1;
        MasterKeyProvider.Wrapped w = master.wrap(raw, aad(k.getName(), next));
        KeyRecord.Version v = new KeyRecord.Version();
        v.setVersion(next);
        v.setState(VersionState.CURRENT);
        v.setCreatedAt(Instant.now());
        v.setMasterKeyId(w.masterKeyId());
        v.setWrapped(w.blob());
        k.getVersions().add(v);
        k.setCurrentVersion(next);
        material.put(k.getName() + ":" + next, raw);
    }

    private void wipe(KeyRecord k, KeyRecord.Version v) {
        v.setState(VersionState.DESTROYED);
        v.setWrapped(null);
        byte[] raw = material.remove(k.getName() + ":" + v.getVersion());
        if (raw != null) {
            Arrays.fill(raw, (byte) 0);
        }
    }

    private byte[] materialFor(KeyRecord k, KeyRecord.Version v) {
        return material.computeIfAbsent(k.getName() + ":" + v.getVersion(), x -> unwrap(k, v));
    }

    private byte[] unwrap(KeyRecord k, KeyRecord.Version v) {
        return master.unwrap(v.getMasterKeyId(), v.getWrapped(), aad(k.getName(), v.getVersion()));
    }

    private static String aad(String name, int version) {
        return name + ":" + version;
    }

    private void commit() {
        try {
            store.saveAll(keys);
        } catch (RuntimeException e) {
            log.error("Persisting key store failed; rolling back in-memory state", e);
            material.clear();
            this.keys = store.loadAll();
            throw new KmsException(HttpStatus.INTERNAL_SERVER_ERROR, "Key store write failed; change not applied");
        }
    }

    private void checkRotationDays(Integer days) {
        if (days != null && (days < 0 || days > 3650)) {
            throw new KmsException(HttpStatus.BAD_REQUEST, "rotationDays must be between 0 (manual) and 3650");
        }
    }

    private KeyRecord require(String name) {
        KeyRecord k = keys.get(name);
        if (k == null) {
            throw new KmsException(HttpStatus.NOT_FOUND, "Key '" + name + "' not found");
        }
        return k;
    }

    private KeyRecord requireActive(String name) {
        KeyRecord k = require(name);
        if (k.getState() == KeyState.DELETED || k.getState() == KeyState.PENDING_DELETION) {
            throw new KmsException(HttpStatus.CONFLICT, "Key '" + name + "' is " + k.getState());
        }
        return k;
    }

    private KeyRecord requireUsable(String name) {
        KeyRecord k = require(name);
        if (k.getState() != KeyState.ENABLED) {
            throw new KmsException(HttpStatus.CONFLICT, "Key '" + name + "' is " + k.getState());
        }
        return k;
    }

    private KeyView view(KeyRecord k) {
        Instant next = k.getRotationDays() != null && k.getRotationDays() > 0 && k.getState() == KeyState.ENABLED
                ? k.getLastRotatedAt().plus(Duration.ofDays(k.getRotationDays())) : null;
        List<VersionView> vs = k.getVersions().stream()
                .map(v -> new VersionView(v.getVersion(), v.getState(), v.getCreatedAt(), v.getMasterKeyId())).toList();
        return new KeyView(k.getName(), k.getDescription(), k.getState(), k.getCreatedAt(), k.getLastRotatedAt(),
                k.getRotationDays(), next, k.getDeletionDate(), k.getCurrentVersion(), vs);
    }
}
