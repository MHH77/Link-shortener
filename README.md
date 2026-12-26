# Link Shortener · One code, multiple destinations

[![Java 17](https://img.shields.io/badge/Java-17-ED8B00)](pom.xml)
[![Spring Boot 3.3.5](https://img.shields.io/badge/Spring_Boot-3.3.5-6DB33F?logo=springboot&logoColor=white)](pom.xml)
[![Maven verification](https://img.shields.io/github/actions/workflow/status/MHH77/Link-shortener/verify.yml?branch=main&label=Maven%20verify&logo=apachemaven)](https://github.com/MHH77/Link-shortener/actions/workflows/verify.yml)
[![Security: JWT](https://img.shields.io/badge/Spring_Security-JWT-246B47?logo=springsecurity&logoColor=white)](src/main/java/org/mhh/auth/SecurityConfig.java)
[![OpenAPI: Swagger UI](https://img.shields.io/badge/OpenAPI-Swagger_UI-176B87?logo=swagger&logoColor=white)](src/main/java/org/mhh/config/SwaggerConfig.java)
![License: not specified](https://img.shields.io/badge/License-not_specified-lightgrey)

Publish a short URL today and change where it leads tomorrow. Guests can shorten a URL without signing up. Account owners can send visitors to different destinations by device, schedule a launch, limit visits, and measure the results through a REST API.

[Quick start](#quick-start) · [Examples](#examples) · [API reference](#api-reference) · [Configuration](#configuration) · [Angular guide](ANGULAR.md) · [Release checklist](RELEASE.md)

## Feature matrix

The same **`POST /api/v1/links`** endpoint serves both columns. Omit authorization for a guest link; include a bearer JWT to create a personal link. The comparison assumes default settings.

| Capability | Guest users | Registered users |
|---|---|---|
| Base62 codes and custom `@aliases` | Yes | Yes |
| Public feature catalog and redirects | Yes | Yes |
| Creation quota | By client IP | By account |
| Link management | One-time management token for deletion, rotation and reports | Owner dashboard with pagination, editing, toggling and deletion |
| Device routing | Default destination | iOS, Android and desktop overrides |
| Launch, expiry and self-destruct | — | `activeFrom`, `expiresAt`, `maxClicks` |
| Password or PIN | — | BCrypt verification per visit |
| Live destination changes and failover | — | Update the primary URL or configure `fallbackUrl` |
| QR downloads | — | SVG and PNG of the short URL |
| Analytics | Token-protected daily counts and date ranges | Live totals, dashboard KPIs, estimated unique visitors, OS, device, browser and referrer breakdowns |

A **visitor** needs no account to follow a personal link. A password, schedule, click budget or disabled state can still prevent access. Workspace keys and moderation credentials have [separate permissions](#additional-apis).

## Architecture

```mermaid
flowchart TD
    A[Angular client or visitor] --> B[Spring Security: CORS and optional JWT]
    B --> C[MVC credential policy and applicable write quota]
    C --> D{Operation}
    D -->|Create| E[Validate URL and feature access]
    E --> F[Reserve alias or encode database ID]
    F --> DB[(H2)]
    D -->|Visit or verify| G{Eligible cache hit?}
    G -->|Yes| H[Conditional database update]
    H -->|Stale| I[Load link and lock counted visits]
    G -->|No| I
    I --> J[Check disabled state, cap, launch and password]
    J --> K[Select device target and evaluate fallback]
    K --> L[Count visit and UTC day]
    H -->|Current| L
    L --> DB
    L --> M[302 redirect or verified destination JSON]
    M -. Successful visit .-> N[Async telemetry executor]
    N -->|Personal links| DB
    D -->|Dashboard| O[Owner-scoped queries]
    O --> DB
```

- **Hybrid access.** Spring Security uses stateless HTTP authentication. JWT validation also checks the persisted login session, account status and role, so revocation can take effect before token expiry.
- **Redirects.** Caffeine caches non-personal targets for up to 10 minutes after last access. A hit still requires a conditional SQL update. A stale entry falls back to a locked read. Personal links bypass this cache; serializing counted visits prevents two requests from spending the final click.
- **Telemetry.** Total clicks and UTC daily counts commit synchronously. The controller submits visitor details to `@Async` after resolution. These breakdowns can lag; a full queue drops telemetry and increments `click.telemetry.dropped`. The executor uses 2–4 workers and a 2,048-task queue.
- **Errors.** Controllers return typed JSON, redirects, images or empty responses. Spring Security handlers and `GlobalExceptionHandler` share the `ErrorResponse` structure. Branch on `code` rather than parsing messages.

## Technology

| Area | Implementation |
|---|---|
| Runtime and web | Java 17, Spring Boot 3.3.5, Spring MVC, Actuator |
| Security | Spring Security OAuth2 Resource Server, Nimbus JWT (HS256), BCrypt cost 12, rotating refresh cookies |
| Persistence | Spring Data JPA, Hibernate, JdbcTemplate, embedded H2, Flyway 10.22.0 |
| Cache and quotas | Caffeine; custom in-memory sliding windows in `WriteQuota` |
| Validation and mapping | Jakarta Bean Validation, Jackson, MapStruct 1.5.3.Final, Lombok |
| API documentation and QR | springdoc-openapi WebMVC UI 2.1.0, ZXing Core 3.5.3 |
| Build and testing | Maven, Spring Boot Maven plugin, Spring Boot Test, JUnit Jupiter, MockMvc, GitHub Actions |

## Project structure

```text
pom.xml                             Maven build and dependency versions
src/main/java/org/mhh/
  LinkShortenerApplication.java     Spring Boot entry point and scheduling
  auth/                             Accounts, JWTs, sessions, profiles and admin APIs
  config/                           CORS, quotas, OpenAPI, telemetry and production checks
  controller/                       Links, redirects, dashboard, workspaces and moderation
  domain/                           URL and workspace entities, moderation states
  dto/  mapper/                     HTTP payloads and MapStruct conversion
  repository/                       Spring Data queries and row locks
  service/                          Policies, analytics, cache, routing helpers and QR
  serviceImpl/                      Link lifecycle and transactional click counting
  exception/  util/                 API error handling and Base62 encoding
src/main/resources/
  application*.properties           Default and prod settings
  db/migration/                     Flyway migrations V1–V10
  static/site/                      Built-in browser client
src/test/java/org/mhh/              API, concurrency, identity and migration tests
ops/                                Packaging, capacity, snapshot and proxy tooling
```

## Quick start

Install **JDK 17**, **Apache Maven** and Git. The repository has no Maven wrapper. No external database or cache server is required. The commands below use Bash; the HTTP examples also use cURL.

```bash
git clone https://github.com/MHH77/Link-shortener.git
cd Link-shortener
java -version
mvn -version
```

Run from the repository root. No environment variables are required locally. To explicitly select the default Angular origin, use `export APP_CORS_ORIGIN=http://localhost:4200`.

```bash
mvn clean verify
mvn spring-boot:run
```

`verify` runs the tests and packages the application. Use `mvn test` for tests alone. Alternatively, start the packaged server with `java -jar target/Link-shortener-1.0-SNAPSHOT.jar`. Run only one instance against the same database file.

Flyway creates or upgrades the local H2 schema at `jdbc:h2:file:./data/link-shortener`. Hibernate validates the schema at startup. The working directory determines where the database lives.

| Local resource | Address |
|---|---|
| Built-in client | [http://localhost:7070/](http://localhost:7070/) |
| API base (prefix) | [http://localhost:7070/api/v1](http://localhost:7070/api/v1) · [Try the feature catalog](http://localhost:7070/api/v1/features) |
| Interactive docs | [Swagger UI](http://localhost:7070/swagger-ui.html) · [OpenAPI JSON](http://localhost:7070/v3/api-docs) |
| Service status | [Health](http://localhost:7070/actuator/health) · [Liveness](http://localhost:7070/actuator/health/liveness) · [Readiness](http://localhost:7070/actuator/health/readiness) |

## Examples

Run these commands in a second terminal. The sample assumes a new database and the default port. Reusing a guest destination, email or alias can return `409`.

### 1. Shorten a public URL

```bash
API=http://localhost:7070/api/v1
curl -i "$API/links" \
  -H 'Content-Type: application/json' \
  -d '{"originalUrl":"https://example.org/docs"}'
```

**201 Created** · Save the `X-Management-Token` response header privately. The server stores only its hash. With ID 1 and the default offset, the response body is:

```json
{
  "originalUrl": "https://example.org/docs",
  "shortUrl": "http://localhost:7070/bfP3Qr",
  "shortCode": "bfP3Qr",
  "expirationDate": null,
  "clickCount": 0
}
```

```bash
curl -I http://localhost:7070/bfP3Qr   # HEAD: inspect Location without counting
curl -i http://localhost:7070/bfP3Qr   # GET: count one visit and return 302
```

### 2. Sign in and create a protected campaign

Register once, then log in. The following Bash example uses `jq` to extract the access token. Replace the example credentials for your own account.

```bash
curl -i "$API/auth/register" \
  -H 'X-CSRF-Guard: 1' -H 'Content-Type: application/json' \
  -d '{"email":"alex@example.org","displayName":"Alex","password":"Local-demo-2026!"}'

TOKEN=$(curl -fsS "$API/auth/login" \
  -H 'X-CSRF-Guard: 1' -H 'Content-Type: application/json' \
  -d '{"email":"alex@example.org","password":"Local-demo-2026!"}' | jq -er '.accessToken')

curl -i "$API/links" \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{
    "originalUrl":"https://example.org/launch",
    "alias":"launch-demo",
    "iosUrl":"https://example.org/ios",
    "androidUrl":"https://example.org/android",
    "desktopUrl":"https://example.org/desktop",
    "fallbackUrl":"https://example.org/backup",
    "maxClicks":50,
    "password":"5731"
  }'
```

**201 Created** · Personal links belong to the account. No management token is issued. The creation response is intentionally smaller than the owner detail returned by `GET /links/{code}`.

```json
{
  "originalUrl": "https://example.org/launch",
  "shortUrl": "http://localhost:7070/@launch-demo",
  "shortCode": "@launch-demo",
  "expirationDate": null,
  "clickCount": 0
}
```

An ordinary visit now returns `403 PASSWORD_REQUIRED`. Verify the PIN as a visitor:

```bash
curl -i "$API/links/@launch-demo/verify" \
  -A 'Mozilla/5.0 (Linux; Android 14)' \
  -H 'Content-Type: application/json' -d '{"password":"5731"}'
```

**200 OK** · With default probe settings, this Android visitor receives:

```json
{"destination":"https://example.org/android"}
```

**Verification spends one visit.** Navigate directly to `destination`. There is no unlock cookie or second short-link request. A wrong password returns `403 INVALID_LINK_PASSWORD` without spending a click.

### 3. Handle a guest attempting a premium option

```bash
curl -i "$API/links" -H 'Content-Type: application/json' \
  -d '{"originalUrl":"https://example.org/offer","maxClicks":1}'
```

**403 Forbidden** · Example timestamp in UTC:

```json
{
  "timestamp": "2026-12-23T11:30:00.000Z",
  "status": 403,
  "error": "Forbidden",
  "message": "REGISTRATION_REQUIRED_FOR_PREMIUM_FEATURE",
  "path": "/api/v1/links",
  "code": "REGISTRATION_REQUIRED_FOR_PREMIUM_FEATURE"
}
```

For `429 RATE_LIMIT_EXCEEDED`, use the `Retry-After` header (seconds). Do not blindly replay a creation, refresh or verification request.

## API reference

Paths in the tables are relative to **`/api/v1`**, except the explicitly marked server-root redirects. Keep the leading `@` when using an alias as a code. **Bearer** means `Authorization: Bearer <accessToken>`. Personal operations require the owning account, including when the caller is an administrator.

### Authentication

Every `/auth` POST requires **`X-CSRF-Guard: 1`**. Supply a nonblank display name (up to 80 characters), a valid email (up to 254) and an account password of at least 12 code points and at most 72 UTF-8 bytes, without NUL.

| Method | Endpoint | Auth required | Description |
|---|---|---|---|
| POST | `/auth/register` | Guard | Create a user; returns account data, 201 |
| POST | `/auth/login` | Guard | Return `accessToken`, `tokenType`, `expiresIn`, `user`; set refresh cookie |
| POST | `/auth/refresh` | Guard + `refresh` cookie | Rotate the refresh token and issue access credentials |
| POST | `/auth/logout` | Guard; send cookie to revoke session | Clear cookie, 204 |
| POST | `/auth/logout-all` | Guard + bearer | Revoke all account sessions, 204 |
| GET, PATCH | `/users/me` | Bearer | Read profile or update `displayName` |
| PUT | `/users/me/password` | Bearer | Supply `currentPassword` and `newPassword`, 204 |

**Angular:** Set `withCredentials: true` on auth requests. The HttpOnly `refresh` cookie is scoped to `/api/v1/auth` with `SameSite=Strict`. Coordinate refresh across tabs: reusing a consumed token revokes the session. Keep the JWT in memory and omit it for guest creation. See [ANGULAR.md](ANGULAR.md).

### Feature catalog, shortening and redirection

| Method | Endpoint | Auth required | Description |
|---|---|---|---|
| GET | `/features` | None | Array of `key`, `title`, `description`, `registeredOnly`, `badge`, `constraints` |
| POST | `/links` or `/urls` | Optional bearer | Create guest or personal link, 201 |
| GET | `/{code}` (server root) | None | Count a successful visit and redirect with 302 |
| HEAD | `/{code}` (server root) | None | Non-counting 302 preview; password and click caps restrict disclosure |
| POST | `/urls/{code}/reports` | None | Submit an abuse report, 202 |

**Creation fields.** Only `originalUrl` is required. Unknown JSON properties are rejected. The catalog describes UI capabilities; for example, `deviceRouting` is a feature key, not a request field.

| Field | Access | Contract |
|---|---|---|
| `originalUrl` | Public | Absolute HTTP(S) URL, maximum 2,048 characters. No embedded credentials or shortener origin. Same URL rules apply to optional destinations. |
| `alias` | Public | Match `[a-z0-9][a-z0-9-]{2,39}`. Omit the `@` in requests. Aliases stay reserved after deletion. |
| `iosUrl`, `androidUrl`, `desktopUrl` | Bearer | Select by User-Agent. Missing override or unknown platform uses `originalUrl`. |
| `maxClicks` | Bearer | Positive integer. Set to 1 for a single visit. Exhaustion returns `410 LINK_BURNED`. |
| `activeFrom` | Bearer | ISO instant, e.g. `2030-06-01T12:00:00Z`. Earlier visits receive `423 LINK_SCHEDULED`. |
| `expiresAt` | Bearer | Future timestamp with offset, after launch if set. The alternative `expirationDate` cannot be combined with it. |
| `password` | Bearer | Nonblank string, at least 4 Java string units and at most 72 UTF-8 bytes. Quote PINs to preserve leading zeros. |
| `fallbackUrl` | Bearer | Backup for expiry or a failed eligible health probe. Never overrides a disabled, burned, scheduled or password gate. |

**Failover:** Expiration selects the backup immediately, or returns 410 without one. Availability checks only run for links with a backup and an allowlisted HTTPS target on port 443. The first request uses the selected target while an asynchronous HEAD probe runs. Transport errors, 404, 410 and 5xx mark it unavailable. Results refresh on access after 30 seconds and expire after five minutes. Probes do not follow redirects.

### Premium link verification and management

| Method | Endpoint | Auth required | Description |
|---|---|---|---|
| POST | `/links/{code}/verify` | Link password, no JWT needed | Return the chosen destination and count a visit |
| GET | `/links/{code}` | Bearer | Owner detail including routing, limits, `passwordProtected`, `enabled` and status |
| PATCH | `/links/{code}` | Bearer | Edit destinations, enabled state or password; see [personal edits](API.md#personal-edits) |
| DELETE | `/links/{code}` | Bearer | Delete the link, 204 |
| GET | `/links/{code}/qr.svg`, `/links/{code}/qr.png` | Bearer | Return SVG or PNG encoding the short URL |

Send `{"enabled":false}` to pause, `{"enabled":true}` to resume, or `{"clearFallback":true}` to remove a backup. Do not combine removal with a new backup. Use `password` to set or rotate protection and `clearPassword:true` to remove it.
Edit iosUrl, androidUrl and desktopUrl independently; clearIos, clearAndroid and clearDesktop restore primary routing.
Reschedule with activeFrom and expiresAt, or remove bounds with clearActiveFrom and clearExpiration.
The click budget remains creation-only for personal links.

### Analytics and dashboard

| Method | Endpoint | Auth required | Description |
|---|---|---|---|
| GET | `/links?page=0&size=20` | Bearer | Newest first, size 1–100. Returns `items`, `page`, `size`, `totalElements`, `totalPages`. |
| GET | `/dashboard/summary` | Bearer | `totalLinks`, `totalClicks`, `activeLinks`, `clicksToday` (UTC) |
| GET | `/dashboard/analytics/report`, `/dashboard/analytics/top-links` | Bearer | Date-filtered personal click series and ranking; [contract and examples](API.md#personal-date-range-analytics) |
| GET | `/links/{code}/analytics/report` | Bearer | Period click series, observed visits, estimated unique visitors and top referrers for one owned code |
| GET | `/links/{code}/analytics` | Bearer | `totalClicks`, `uniqueClicks`, `os`, `devices`, `browsers`, `referrers`, `days` |

Status precedence is `DISABLED` → `BURNED` → `SCHEDULED` → `EXPIRED` → `ACTIVE`. An expired link can still serve its backup. Daily rows cover the last 30 UTC calendar days with activity. Detailed visit records are purged daily at 03:10 UTC after 90 days. Unique counts estimate visitors using a keyed hash of code, IP and User-Agent. Referrers are hostnames or `Direct`, limited to the top 100. Lifetime counters can exceed retained breakdown totals.

### Additional APIs

<details>
<summary>Guest management, workspaces, administration and moderation</summary>

The paths below also use the `/api/v1` prefix. **Token** means `X-Management-Token`; **key** means `X-Workspace-Key`. Do not combine credentials except for workspace claims and link membership as indicated.

| Method | Endpoint | Auth required | Description |
|---|---|---|---|
| GET | `/urls/{code}` | None | Non-personal preview. Workspace membership hides the counter; personal links return 404. |
| DELETE | `/urls/{code}` | Token | Remove a non-personal link |
| POST | `/urls/{code}/management-token` | Token | Rotate token; read the new response header |
| PATCH | `/urls/{code}` | Token + legacy edits enabled | Change destination or expiration |
| GET | `/urls/{code}/analytics`, `/urls/{code}/analytics/report` | Token | Recent daily counts or inclusive date range |
| GET, POST | `/workspaces` | Bearer | List owned workspaces or create with `name` |
| POST | `/workspaces` | None, empty body | Create a key-based workspace |
| POST | `/workspaces/claim` | Bearer + full key | Claim an unowned workspace |
| GET, PATCH, DELETE | `/workspaces/{id}` | Bearer | Read, rename or delete an owned workspace |
| GET, POST, DELETE | `/workspaces/{id}/key`, `/workspaces/{id}/analytics-key` | Bearer | Inspect, issue/rotate or revoke a key |
| GET, POST | `/workspaces/{id}/links` | Bearer | List by `beforeId` or create a workspace link |
| GET, PATCH, DELETE | `/workspaces/{id}/links/{code}` | Bearer | View, edit or delete a workspace link |
| POST | `/workspaces/{id}/links/{code}/management-token` | Bearer | Rotate the link token |
| GET | `/workspaces/{id}/links/{code}/analytics`, `/workspaces/{id}/links/{code}/analytics/report` | Bearer | Link history or date range |
| GET | `/workspaces/{id}/analytics/report`, `/workspaces/{id}/analytics/top-links` | Bearer | Workspace totals and rankings |
| POST | `/urls` | Full key | Create inside a key-based workspace |
| POST, DELETE | `/workspaces/me/key` (POST), `/workspaces/me` (DELETE) | Full key | Rotate access or delete workspace |
| PUT, DELETE | `/workspaces/me/links/{code}` | Full key + token | Attach or detach a link |
| GET | `/workspaces/me/links`, `/workspaces/me/analytics-key` | Full or analytics key | List links or inspect analytics access |
| POST, DELETE | `/workspaces/me/analytics-key` | Full key | Issue or revoke delegated access |
| GET | `/workspaces/me/analytics/report`, `/workspaces/me/analytics/top-links` | Full or analytics key | Workspace totals and rankings |
| GET | `/admin/users`, `/admin/users/{id}` | ADMIN bearer | List or inspect accounts |
| PATCH | `/admin/users/{id}/roles`, `/admin/users/{id}/status` | ADMIN bearer | Set role or account status |
| GET | `/moderation/reports`, `/moderation/decisions` | `X-Moderator-Token` | Pending reports or decision history |
| GET, PUT | `/moderation/links/{code}` | `X-Moderator-Token` | Inspect or review with required `disabled` query parameter |

Range reports and rankings require `from` and `to` as inclusive ISO dates within the last 30 UTC calendar days. Rankings accept `limit` from 1 to 50 (default 10). See [API.md](API.md) for workspace workflows.

</details>

## Configuration

Source: [default properties](src/main/resources/application.properties), [production overrides](src/main/resources/application-prod.properties) and constructor defaults in [auth](src/main/java/org/mhh/auth), [config](src/main/java/org/mhh/config) and [services](src/main/java/org/mhh/service). Uppercase names below are environment inputs; dotted names are Spring properties, usable as `--property=value` arguments. Defaults apply unless overridden.

### Server, storage and browser access

| Setting | Local default | Production behavior or purpose |
|---|---|---|
| `server.port` | `7070` | Application listener |
| `app.base-url` / `APP_BASE_URL` | `http://localhost:7070` | Required HTTPS origin in prod, no path or trailing slash. Change this too when changing ports. |
| `app.cors-origin` / `APP_CORS_ORIGIN` | `http://localhost:4200` | Prod defaults to blank (no CORS mapping). Set one exact HTTPS origin, without trailing slash. |
| `spring.datasource.url` / `LINK_DATABASE_URL` | `jdbc:h2:file:./data/link-shortener` | Prod requires a file-backed H2 JDBC URL |
| `spring.datasource.username` | `sa` | Database user |
| `spring.datasource.password` / `LINK_DATABASE_PASSWORD` | Unset | Nonblank password required in prod |
| `spring.datasource.hikari.data-source-properties[IFEXISTS]` / `LINK_DATABASE_MUST_EXIST` | Not set locally | Prod defaults to `true`; prevents accidental creation at a wrong path |
| `app.moderation-token` / `MODERATOR_TOKEN` | Blank, moderator access denied | Required in prod, at least 32 characters |

CORS applies to `/api/**`, permits credentials and GET, POST, PATCH, PUT, DELETE and OPTIONS, and exposes `X-Management-Token` and `Retry-After`. Root redirects are browser navigation targets outside this mapping.

### Identity, limits and routing

| Setting | Default | Meaning |
|---|---|---|
| `JWT_SECRET` | Generated locally at startup | Base64 encoding of at least 32 random bytes. Required in prod. Changing it invalidates signed access tokens. |
| `JWT_ISSUER` / `JWT_AUDIENCE` | `link-shortener` / `link-api` | Nonblank JWT issuer and audience |
| `JWT_SECONDS` | `600` | Access lifetime, 1–1,800 seconds |
| `REFRESH_SECONDS` | `1209600` | Session lifetime, greater than access lifetime and at most 7,776,000 seconds |
| `COOKIE_SECURE` | `false` | Set to `true` and required in prod |
| `INITIAL_ADMIN_EMAIL` / `INITIAL_ADMIN_PASSWORD` | Unset | Supply both to bootstrap the first admin when none exists |
| `AUTH_PER_MINUTE` | `20` | Separate quota for auth writes and password changes |
| `app.writes-per-minute` / `WRITES_PER_MINUTE` | `30` | Shared quota for selected writes, including creation, personal edits/deletes, verification and abuse reports |
| `app.redirect-cache-size` | `10000` | Maximum Caffeine target entries |
| `url-shortener.id-offset` | `1000000000` | Added to the database ID before Base62 encoding |
| `url-shortener.min-short-url-length` | `6` | Declared only; the encoder does not pad or enforce this value |
| `app.legacy-token-edits` | `false` | Enable legacy token-based PATCH only if required |
| `FAILOVER_HTTPS_HOSTS` | Empty | Comma-separated trusted lowercase hostnames for availability probes |
| `TELEMETRY_SECRET` | Generated at startup | Separate Base64 key of at least 32 bytes. Set a stable value to keep estimates consistent across restarts. |

Each quota uses a rolling 60-second window, keyed by authenticated principal or remote IP. Both quotas must be positive. Each limiter tracks up to 10,000 clients per process. GET, HEAD and OPTIONS do not consume these quotas. See [WebConfig](src/main/java/org/mhh/config/WebConfig.java) for the exact route list.

<details>
<summary>Framework defaults and production-only overrides</summary>

| Property | Value | Scope |
|---|---|---|
| `spring.jpa.hibernate.ddl-auto` | `validate` | Validate Flyway-managed schema |
| `spring.flyway.baseline-version` | `1` | Baseline version |
| `spring.jpa.show-sql`, `spring.jpa.open-in-view` | `false` | SQL output and open-session-in-view disabled |
| `spring.jackson.deserialization.fail-on-unknown-properties`, `spring.jackson.deserialization.fail-on-numbers-for-enums` | `true` | Strict JSON inputs |
| `spring.main.banner-mode` | `off` | Startup |
| `logging.level.root`, `logging.level.org.mhh` | `warn`, `info` | Logging |
| `springdoc.swagger-ui.path`, `springdoc.api-docs.path` | `/swagger-ui.html`, `/v3/api-docs` | Local documentation |
| `springdoc.swagger-ui.enabled`, `springdoc.api-docs.enabled` | `false` | Prod only |
| `management.endpoint.health.probes.enabled` | `true` | Health probes |
| `management.endpoint.health.group.readiness.include` | `readinessState,db` | Readiness includes the database |
| `server.address`, `management.server.address` | `127.0.0.1` | Prod only |
| `server.shutdown` | `graceful` | Prod only |
| `server.forward-headers-strategy` | `native` | Prod only |
| `server.tomcat.remoteip.internal-proxies` | `127[.]0[.]0[.]1` | Prod trusted proxy |
| `server.tomcat.remoteip.remote-ip-header` | `X-Forwarded-For` | Prod client address |
| `management.server.port` | `7071` | Prod management listener |
| `management.endpoints.web.exposure.include` | `health,metrics` | Prod management exposure |
| `management.metrics.distribution.percentiles.http.server.requests` | `0.95,0.99` | Prod HTTP latency percentiles |

</details>

## Production deployment

1. Provision a persistent H2 file and back it up before migrations. For an intentional first creation only, set `LINK_DATABASE_MUST_EXIST=false`, then restore the default for subsequent starts.
2. Supply the required prod values through the deployment environment. Use a stable JWT secret and an independent telemetry key. Keep the management listener private.
3. Start the verified artifact with `java -jar target/Link-shortener-1.0-SNAPSHOT.jar --spring.profiles.active=prod`. Route public HTTPS traffic through a local reverse proxy to port 7070; see [ops/Caddyfile](ops/Caddyfile).
4. Check `http://127.0.0.1:7071/actuator/health/readiness` before sending traffic. Test a redirect, a protected visit and an owner dashboard read through the deployed origin.

The file database, quotas, cache, probe state and async queue are local to one process. Plan capacity and recovery accordingly. [RELEASE.md](RELEASE.md) covers deployment checks and recovery. The [CI workflow](.github/workflows/verify.yml) runs Maven verification and the packaged application checks on Windows with Java 17.

## License

No project license is declared in the repository or Maven descriptor.
