# platform-cloud

Multi-module Spring Cloud platform: service discovery, centralized configuration, admin console,
authentication, data encryption (KMS) and event-driven services.

## Modules

| Module | Purpose |
|---|---|
| `platform-discovery-server` | Eureka service registry |
| `platform-config-server` | Spring Cloud Config server (JDBC backend) |
| `platform-admin-server` | Spring Boot Admin console |
| `platform-api-gateway` | Single entry point for backend services |
| `platform-auth-service` | Pluggable authentication (JWT, JAAS, cert, Kerberos, SAML) |
| `platform-data-encryption` | Key management and envelope encryption service |
| `platform-event-producer-service` / `platform-event-consumer-service` | Kafka event services |
| `platform-compaction-service` | Compaction service |

## Build

```
./mvnw clean package
```

## Configuration

Credentials are never committed. The config server requires `DB_USERNAME` and `DB_PASSWORD`
environment variables.

## Deployment

- `.docker/` - local Docker Compose stack
- `.kube/` - Kubernetes manifests
- `.scripts/` - tooling setup scripts
- `documentation/architecture/` - architecture diagrams
