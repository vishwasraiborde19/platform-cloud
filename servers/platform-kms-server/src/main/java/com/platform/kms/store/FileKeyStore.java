package com.platform.kms.store;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;
import com.platform.kms.config.KmsProperties;
import com.platform.kms.keys.KeyRecord;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class FileKeyStore implements KeyStore {

    private final ObjectMapper mapper = JsonMapper.builderWithJackson2Defaults()
            .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(SerializationFeature.INDENT_OUTPUT).build();
    private final Path path;

    public FileKeyStore(KmsProperties props) {
        this.path = Path.of(props.getStorePath()).toAbsolutePath();
    }

    @Override
    public Map<String, KeyRecord> loadAll() {
        if (!Files.exists(path)) {
            return new LinkedHashMap<>();
        }
        try {
            return mapper.readValue(path.toFile(),
                    mapper.getTypeFactory().constructMapType(LinkedHashMap.class, String.class, KeyRecord.class));
        } catch (JacksonException e) {
            throw new UncheckedIOException("Cannot read key store " + path, new IOException(e.getMessage(), e));
        }
    }

    @Override
    public void saveAll(Map<String, KeyRecord> keys) {
        try {
            Files.createDirectories(path.getParent());
            Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
            mapper.writeValue(tmp.toFile(), keys);
            try {
                Files.setPosixFilePermissions(tmp, PosixFilePermissions.fromString("rw-------"));
            } catch (UnsupportedOperationException ignored) {
                // non-POSIX filesystem (Windows): rely on directory ACLs
            }
            try {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot write key store " + path, e);
        } catch (JacksonException e) {
            throw new UncheckedIOException("Cannot write key store " + path, new IOException(e.getMessage(), e));
        }
    }
}
