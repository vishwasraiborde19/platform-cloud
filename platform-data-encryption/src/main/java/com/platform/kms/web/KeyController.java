package com.platform.kms.web;

import com.platform.kms.keys.KeyService;
import com.platform.kms.keys.KeyService.KeyView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Key lifecycle administration (role KEY_ADMIN). Never returns key material. */
@RestController
public class KeyController {

    public record CreateKey(@NotBlank String name, String description, @Min(0) @Max(3650) Integer rotationDays) {}

    public record RotationPolicy(@Min(0) @Max(3650) Integer rotationDays) {}

    public record Deletion(@Min(0) @Max(365) Integer waitDays) {}

    private final KeyService keys;

    public KeyController(KeyService keys) {
        this.keys = keys;
    }

    @PostMapping("/api/v1/keys")
    @ResponseStatus(HttpStatus.CREATED)
    KeyView create(@Valid @RequestBody CreateKey r) {
        return keys.create(r.name(), r.description(), r.rotationDays());
    }

    @GetMapping("/api/v1/keys")
    List<KeyView> list() {
        return keys.list();
    }

    @GetMapping("/api/v1/keys/{name}")
    KeyView get(@PathVariable String name) {
        return keys.get(name);
    }

    @PostMapping("/api/v1/keys/{name}/rotate")
    KeyView rotate(@PathVariable String name) {
        return keys.rotate(name);
    }

    @PutMapping("/api/v1/keys/{name}/rotation")
    KeyView rotation(@PathVariable String name, @Valid @RequestBody RotationPolicy r) {
        return keys.setRotationPolicy(name, r.rotationDays());
    }

    @PostMapping("/api/v1/keys/{name}/enable")
    KeyView enable(@PathVariable String name) {
        return keys.setEnabled(name, true);
    }

    @PostMapping("/api/v1/keys/{name}/disable")
    KeyView disable(@PathVariable String name) {
        return keys.setEnabled(name, false);
    }

    @PostMapping("/api/v1/keys/{name}/schedule-deletion")
    KeyView scheduleDeletion(@PathVariable String name, @Valid @RequestBody(required = false) Deletion d) {
        return keys.scheduleDeletion(name, d == null ? null : d.waitDays());
    }

    @PostMapping("/api/v1/keys/{name}/cancel-deletion")
    KeyView cancelDeletion(@PathVariable String name) {
        return keys.cancelDeletion(name);
    }

    @DeleteMapping("/api/v1/keys/{name}/versions/{version}")
    KeyView destroyVersion(@PathVariable String name, @PathVariable int version) {
        return keys.destroyVersion(name, version);
    }

    @GetMapping("/api/v1/master")
    Map<String, Object> master() {
        return keys.masterStatus();
    }

    /** After adding a new master key and switching platform.kms.master.active, move all key material onto it. */
    @PostMapping("/api/v1/master/rewrap")
    Map<String, Integer> rewrap() {
        return Map.of("rewrapped", keys.rewrapUnderActiveMaster());
    }
}
