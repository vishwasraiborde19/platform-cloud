# platform-auth-service

Pluggable authentication service (port 9200). Each authentication model is a separate package, a separate
`@ConfigurationProperties` class and a separate config file, and only exists as a bean when enabled.

| Model    | Package    | Config file                    | Browser entry     |
|----------|------------|--------------------------------|-------------------|
| JWT      | `jwt`      | `config/auth/jwt.yml`          | token format, bearer filter, `/.well-known/jwks.json` |
| JAAS     | `jaas`     | `config/auth/jaas.yml`         | login form        |
| SAML 2.0 | `saml`     | `config/auth/saml.yml`         | `/login/saml`     |
| X.509    | `cert`     | `config/auth/cert.yml`         | `/login/cert`     |
| Kerberos | `kerberos` | `config/auth/kerberos.yml`     | `/login/kerberos` |

Override any file without rebuilding by placing `./config/auth/<model>.yml` next to the jar (loaded last, wins).
Adding a model = implement `AuthProvider` (and optionally `SecurityContributor`) in a new package.

## Flows
- **Login interceptor**: unauthenticated browser requests are redirected to `/login?returnTo=<path>`; only same-origin
  paths are honoured. API paths get 401.
- **App-initiated (browser)**: `GET /api/v1/auth/authorize?client_id&redirect_uri&state` -> login -> redirect to the
  registered `redirect_uri?code=...` -> `POST /api/v1/auth/token` `{grant_type: authorization_code, code, client_id, client_secret}`.
- **App-initiated (backend)**: `POST /api/v1/auth/token` `{grant_type: credentials, method: jaas|cert|kerberos, ...}`.
- **Validation**: verify locally with `/.well-known/jwks.json` (RS256) or `POST /api/v1/auth/introspect`.
- **Admin**: `/admin` (needs `ROLE_PLATFORM_ADMIN`, granted via `platform.auth.admin.principals|roles`): view effective
  config (secrets masked), enable/disable models at runtime, list registered apps.

## Run locally
```
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```
Dev users: `admin/admin123` (admin), `alice/alice123`; demo app `demo-app` / `demo-secret`. Dev profile only.

## Known limits (next iterations)
- Admin toggles are in-memory (lost on restart); app registry and auth codes are in-memory (single instance).
- SAML: unsigned AuthnRequests, no SP signing/encryption keys yet; SAML/Kerberos/cert are untested against real
  IdP/KDC/CA (they need that infrastructure). Cert needs `server.ssl.client-auth=want` + trust store.
- No refresh tokens, token revocation or rate limiting on `/login` and `/token`.
