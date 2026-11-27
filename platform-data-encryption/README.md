# platform-data-encryption

Key management service (KMS) + encryption as a service (port 9300). AES-256-GCM, envelope encryption, versioned keys,
manual and policy-driven rotation.

## Model
- **Master key(s)** (`platform.kms.master`) - root of trust, supplied from env/secret store, never stored with the data.
- **Keys** - named, versioned. Material is stored only *wrapped* under a master key (`data/keystore.json`, AAD-bound to
  key+version). Exactly one `CURRENT` version encrypts; older `DECRYPT_ONLY` versions keep old data readable.
- **Ciphertext** is self-describing: `kms:1:<key>:<version>:<b64url(iv|ct|tag)>`. Optional *encryption context* is
  authenticated (AAD) and must be re-supplied to decrypt - use it to bind data to a tenant/record.

## API (HTTP Basic; TLS required in real use)
Admin (`KEY_ADMIN`, cannot encrypt/decrypt - separation of duties):

| Call | Purpose |
|------|---------|
| `POST /api/v1/keys` `{name, description, rotationDays}` | create key (v1) |
| `GET /api/v1/keys`, `GET /api/v1/keys/{name}` | metadata only, never material |
| `POST /api/v1/keys/{name}/rotate` | new CURRENT version |
| `PUT /api/v1/keys/{name}/rotation` `{rotationDays}` | auto-rotation policy (0 = manual) |
| `POST /api/v1/keys/{name}/enable` / `disable` | disabled key refuses all crypto |
| `POST /api/v1/keys/{name}/schedule-deletion` `{waitDays}` / `cancel-deletion` | delayed, reversible deletion |
| `DELETE /api/v1/keys/{name}/versions/{v}` | irreversibly destroy an old version |
| `GET /api/v1/master`, `POST /api/v1/master/rewrap` | master-key status / move all keys to the active master |

Crypto (`KEY_USER` + per-client `allowed-keys`):

| Call | Purpose |
|------|---------|
| `POST /api/v1/crypto/encrypt` `{key, plaintext(b64), context}` | encrypt up to 4 MiB |
| `POST /api/v1/crypto/decrypt` `{ciphertext, context}` | decrypt (any non-destroyed version) |
| `POST /api/v1/crypto/reencrypt` `{ciphertext, context, newContext}` | move to current version, plaintext never leaves |
| `POST /api/v1/crypto/data-key` `{key, context, returnPlaintext}` | envelope encryption: plaintext + wrapped data key |
| `GET /api/v1/crypto/random?bytes=` | CSPRNG bytes |

### At rest
Small values: `encrypt` before storing. Large data/files: `data-key`, encrypt locally with the plaintext key, discard it,
store the wrapped key beside the data. After a rotation, `reencrypt` (or re-wrap data keys) to migrate, then
`DELETE .../versions/{old}`.

### In transit
Use TLS/mTLS for the channel (`server.ssl.*`, sample in `application.yml`). For message-level protection (queues, events,
payloads crossing untrusted hops) the sender `encrypt`s / uses a data key and the receiver `decrypt`s with the same
context; only ciphertext travels.

## Rotation
- **Data keys**: manual `rotate`, or `rotationDays` policy checked every `maintenance-interval` (default 1h).
- **Master key**: add `m2`, set `platform.kms.master.active=m2`, restart, `POST /api/v1/master/rewrap`, then remove `m1`.

## Run
```
mvn spring-boot:run -Dspring-boot.run.profiles=dev
curl -u kms-admin:admin123 -H 'Content-Type: application/json' -d '{"name":"app-orders","rotationDays":90}' localhost:9300/api/v1/keys
curl -u demo-app:demo-secret -H 'Content-Type: application/json' -d '{"key":"app-orders","plaintext":"aGVsbG8="}' localhost:9300/api/v1/crypto/encrypt
```
Dev profile uses a fixed master key and plaintext secrets - never outside local dev. Audit trail: logger `kms.audit`
(never contains plaintext or key material).

## Known limits
- Key store is a local file: single instance, back up `data/` (loss of it = loss of all keys). Implement `KeyStore` for a DB to scale out.
- Master keys come from config, not an HSM/cloud KMS; the `MasterKeyProvider` is the seam to replace.
- AES-256-GCM only (no asymmetric/sign/HMAC keys yet); clients are static config (could validate platform-auth-service JWTs instead).
- Auto-rotation/deletion run in-process on the hourly schedule, not at the exact instant.
