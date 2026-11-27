# platform-cloud

Multi-module Spring Cloud platform: service discovery, centralized configuration, admin console,
authentication, data encryption (KMS) and event-driven services.

## Layout

```
platform-cloud/
├── pom.xml                       aggregator + shared versions
├── sdk/                          libraries other services depend on (plain jars, no main class)
│   ├── platform-compaction       JSON compaction (Jackson only)
│   ├── platform-data-management  encrypt / decrypt data through the KMS over REST
│   └── platform-messaging        event envelope, Kafka publisher, consumer support (retry + dead-letter)
└── servers/                      deployable Spring Boot apps, one image each
    └── platform-*/
```

## Modules

### SDK
| Module | Purpose |
|---|---|
| `platform-compaction` | Minify JSON, drop nulls/empties, sort keys. In-process, no framework. |
| `platform-data-management` | `DataProtection` API (encrypt, decrypt, re-encrypt, data keys) with a REST client for `platform-kms-server`. Auto-configured when `platform.data-management.kms.url` is set. |
| `platform-messaging` | `Event` envelope, `EventPublisher`, `EventReader`, and a retry + dead-letter error handler for `@KafkaListener`. |

### Servers
| Module | Purpose |
|---|---|
| `platform-discovery-server` | Eureka service registry |
| `platform-config-server` | Spring Cloud Config server (JDBC backend) |
| `platform-admin-server` | Spring Boot Admin console |
| `platform-api-gateway` | Single entry point for backend services |
| `platform-auth-service` | Pluggable authentication (JWT, JAAS, cert, Kerberos, SAML) |
| `platform-kms-server` | Key storage, rotation, access policy; serves encrypt/decrypt over REST. Call it through `platform-data-management`. |
| `platform-event-producer-service` | HTTP front door to the messaging publisher, for callers that cannot use the SDK |
| `platform-event-consumer-service` | Example consumer built on the messaging SDK |
| `platform-compaction-service` | Thin REST wrapper around `platform-compaction`, for non-JVM callers |

## Build

`pom.xml` at the root is the aggregator and holds the shared Boot / Spring Cloud / Admin versions.

```
./mvnw clean package                                   # everything
./mvnw -pl servers/platform-compaction-service -am package     # one module plus the libraries it needs
```

SDK modules are plain jars with no main class. Servers are the deployable Spring Boot apps. SDKs must never depend on
servers; servers may depend on SDKs.

> `platform-config-server` currently does not compile: `PropertyImpl` references classes that are not in the
> repository (`AdminDtos`, `RefreshTarget`, `RefreshTargetRepo`, a `hotreload` service). Build the rest with
> `-pl '!servers/platform-config-server'` until they are restored.

## Configuration

Credentials are never committed. The config server requires `DB_USERNAME` and `DB_PASSWORD`
environment variables.

## Deployment

- `.docker/` - local Docker Compose stack
- `.kube/` - Kubernetes manifests (named by service; independent of the folder layout)
- `.scripts/` - tooling setup scripts
- `documentation/architecture/` - architecture diagrams
