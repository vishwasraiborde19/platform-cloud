# platform-data-management (SDK)

Encrypt and decrypt data with keys held by `platform-kms-server`, over REST. The application never handles key
material (except short-lived data keys it asks for). Key storage, rotation and access policy live in the server;
this module is only the client side.

```xml
<dependency>
  <groupId>com.platform</groupId>
  <artifactId>platform-data-management</artifactId>
</dependency>
```

```yaml
platform:
  data-management:
    kms:
      url: https://kms.internal:9300     # setting this switches the SDK on
      client-id: orders-service          # a client registered in the KMS
      client-secret: ${KMS_SECRET}
      connect-timeout: 2s
      read-timeout: 10s
```

```java
@Autowired DataProtection data;

String stored = data.encryptText("app-orders", "4111-1111", Map.of("customer", "c-42"));
String back   = data.decryptText(stored, Map.of("customer", "c-42"));   // same context required
```

| Method | Use |
|---|---|
| `encrypt` / `decrypt` (+ `*Text`) | values up to 4 MiB |
| `reencrypt` | move stored ciphertext to the current key version after a rotation |
| `dataKey` | envelope encryption of large data: encrypt locally with `plaintext()`, wipe it, store `wrapped()` |

Failures throw `DataProtectionException` (`status()` is the HTTP status, `0` if the KMS was unreachable). To use
another transport or a fake in tests, provide your own `DataProtection` bean; the auto-configuration backs off.
