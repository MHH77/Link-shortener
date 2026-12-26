# Link shortener

## Home page and personal dashboard

Development: http://localhost:7070/swagger-ui.html and /v3/api-docs. Use the
exact Angular origin http://localhost:4200. Routes below use prefix /api/v1.

GET /features returns an array of key, title, description, badge, registeredOnly and constraints.
POST /links (also /urls) accepts originalUrl and optional alias for guests. Send a
bearer token for a personal link; no management token is issued for personal links.
Guest premium fields return 403 REGISTRATION_REQUIRED_FOR_PREMIUM_FEATURE.
Example personal POST (201, shortCode includes the @ for aliases):

```json
{"originalUrl":"https://example.org/start","alias":"launch","iosUrl":"https://example.org/ios",
 "androidUrl":"https://example.org/android","desktopUrl":"https://example.org/web",
 "maxClicks":50,"activeFrom":"2030-01-01T00:00:00Z","expiresAt":"2030-02-01T00:00:00Z",
 "fallbackUrl":"https://example.org/closed","password":"5731"}
```

GET /{code} at the server root returns 302, 423 before launch, 410 if burned,
disabled or expired without fallback, or 403 PASSWORD_REQUIRED. Present a PIN form
on 403; POST /links/{code}/verify with {"password":"5731"} returns {"destination":"..."}.
Navigate directly to destination: verification already counted the visit. Do not retry
automatically. HEAD cannot disclose capped or locked targets. Fallback never bypasses
a click limit, password, launch lock or moderation.

Bearer only, scoped to the current account:

- GET /links?page=0&size=20 (1–100), GET /links/{code}, GET /dashboard/summary.
- PATCH /links/{code} accepts the personal edits below;
  DELETE /links/{code} returns 204.
- GET /links/{code}/analytics returns lifetime clicks, up to 30 UTC days and
  asynchronous 90-day unique estimates and breakdowns (top 100 referrers).
- GET /links/{code}/qr.png or /qr.svg encodes the short URL.


### Personal date-range analytics

`GET /api/v1/dashboard/analytics/report?from=2026-12-24&to=2026-12-25`
returns exact recorded clicks across the caller's current personal links, regardless
of link status. Deleted, guest and workspace links (even in an owned workspace)
do not contribute. Both ISO dates are required, inclusive and ordered, within
today and the preceding 29 UTC dates. Send calendar dates, not local timestamps.

Example 200 JSON: `{"from":"2026-12-24","to":"2026-12-25","totalClicks":3,"days":[{"day":"2026-12-24","clicks":3},{"day":"2026-12-25","clicks":0}]}`.
Render `days` directly: every selected date appears once, oldest first, even for
empty accounts. `totalClicks` is the sum for the selection, not lifetime clicks.

Personal reports are read-only GETs: USER/ADMIN bearer, own data only; no body,
pagination, cookies, CSRF guard or key headers. `Cache-Control: no-store`.
400 `VALIDATION_FAILED` for missing/invalid dates or range; 400
`CONFLICTING_CREDENTIALS` for mixed credentials; 401 for missing/invalid bearer.
Existing summary, link analytics and workspace endpoints remain unchanged.

`GET /api/v1/dashboard/analytics/top-links?from=2026-12-24&to=2026-12-25&limit=10`
uses the same bearer, scope, date rules, headers and errors. Optional integer
`limit` is 1–50, default 10; invalid bounds or type return 400 `VALIDATION_FAILED`.
Example 200 JSON: `[{"shortCode":"@winter","clicks":2},{"shortCode":"@guide","clicks":1}]`.
Only codes with recorded clicks in the selected period appear, in descending
click order then ascending code order for ties. No matches returns `[]`.
Use the returned order and keep the `@` in aliases. Do not sum a limited
ranking to populate the chart total; use `dashboard/analytics/report` instead.

`GET /api/v1/links/{code}/analytics/report?from=2026-12-25&to=2026-12-25`
uses the same dates and credentials. Supply the exact `shortCode` from the ranking.
Missing, deleted and foreign links return 404 `LINK_NOT_FOUND`, including for ADMIN.
Example 200 JSON:

```json
{"clicks":{"from":"2026-12-25","to":"2026-12-25","totalClicks":3,"days":[{"day":"2026-12-25","clicks":3}]},"observedVisits":2,"estimatedUniqueVisitors":1,"topReferrers":[{"referrer":"Direct","visits":2}]}
```

`clicks` is the exact daily report for this code. The other fields use asynchronous
visit records timestamped from `from` at 00:00Z up to (excluding) the midnight
after `to`. Observations can lag, be dropped, or cross midnight separately from
the click. Do not use these as billing counts. Unique visitors are estimated
across the entire interval, not summed daily. Referrers are hostnames or `Direct`,
at most 100, ordered by visits descending then name ascending. No observations:
two zero counts and `topReferrers: []`. No raw visitor identifiers are returned.
Use the existing `/links/{code}/analytics` for lifetime/retention-wide detail.

### Personal edits

`PATCH /api/v1/links/{code}` with application/json and Authorization: Bearer (own
USER or ADMIN links only; no cookie, CSRF guard or key headers). Keep the @ prefix.
Send only changes. Missing or null values and false clear flags do nothing.
At least one change is required. Setting and clearing the same field conflicts.
All edits commit together; the code, counters, moderation and click budget survive.
Existing originalUrl, fallbackUrl, clearFallback and enabled (including false) still work.

Set or rotate with `{"password":"sample-pin-8246"}`, remove with `{"clearPassword":true}`.
Like creation, use a nonblank string of at least four UTF-16 units, at most
72 UTF-8 bytes, untrimmed. Only a BCrypt hash is stored. The next protected
visit requires the new password; removal makes ordinary redirects possible again.

Device overrides: `{"iosUrl":"https://example.org/ios","androidUrl":"https://example.org/v2","clearDesktop":true}`.
Pair iosUrl, androidUrl, desktopUrl with clearIos, clearAndroid, clearDesktop
respectively. Each URL must be absolute HTTP(S), at most 2048 characters, without
credentials, encoded CR/LF/NUL or the public shortener origin (400 VALIDATION_FAILED;
an overlong target may return URL_TOO_LONG). Clearing restores originalUrl for
that device. Existing fallback, password and visit limits still apply. Reload
detail for the three nullable URL strings; editing never spends a visit.

Schedule: `{"activeFrom":"2030-04-01T03:30:00+03:30","expiresAt":"2030-05-01T00:00:00Z"}`
or `{"clearActiveFrom":true,"clearExpiration":true}`. ISO offset timestamps
(Z or explicit offset, years 0001–9999, max 40 characters, microsecond precision).
Start inclusive (past allowed); new end exclusive, strictly future and after
the resulting start, including any retained bound. Invalid format: 400
VALIDATION_FAILED; invalid order or past end: 400 INVALID_LINK_LIMIT.
Compare instants in UTC. A future launch blocks visits (423); expiry triggers
fallback or 410. Clearing a bound never restores a spent visit. Detail returns
activeFrom and expiresAt as nullable instants; PATCH returns expirationDate.

200 no-store, existing UrlResponse (expirationDate nullable, clickCount integer):
`{"shortCode":"@protect","shortUrl":"http://localhost:7070/@protect","originalUrl":"https://example.org/start","expirationDate":null,"clickCount":0}`.
Discard password input and reload GET /api/v1/links/{code} for passwordProtected
and full settings. 400 INVALID_PATCH (empty/conflict), INVALID_LINK_PASSWORD
(password rules), VALIDATION_FAILED (malformed input), CONFLICTING_CREDENTIALS
(mixed headers); 401 missing/invalid bearer; 404 LINK_NOT_FOUND for missing
or foreign codes; 429 RATE_LIMIT_EXCEEDED with Retry-After seconds.

## Identity API

Prefix /api/v1. Use application/json for bodies; unknown properties are rejected.
Every auth POST requires `X-CSRF-Guard: 1`. Bearer means `Authorization: Bearer <accessToken>`.
See [Angular integration and operations](ANGULAR.md).

| Method and path | Authorization | Example body or parameters | Success |
|---|---|---|---|
| POST /auth/register | public | {"email":"dev@example.org","displayName":"Dev","password":"<new passphrase>"} | 201 profile; 409 EMAIL_ALREADY_EXISTS |
| POST /auth/login | public | {"email":"dev@example.org","password":"<existing passphrase>"} | 200 access + Set-Cookie |
| POST /auth/refresh | refresh cookie | none | 200 access + replacement cookie |
| POST /auth/logout | refresh cookie (idempotent) | none | 204 clear cookie, revoke family |
| POST /auth/logout-all | bearer | none | 204 clear cookie, revoke all |
| GET /users/me | bearer | none | 200 profile |
| PATCH /users/me | bearer | {"displayName":"Dev 2"} | 200 profile |
| PUT /users/me/password | bearer | {"currentPassword":"<old passphrase>","newPassword":"<new passphrase>"} | 204 sign in again; 403 wrong password |
| GET /admin/users | ADMIN bearer | ?page=0&size=25 (zero-based, 1–100) | 200 profile array, oldest first, [] at end |
| GET /admin/users/{id} | ADMIN bearer | UUID | 200 profile |
| PATCH /admin/users/{id}/roles | ADMIN bearer | {"role":"ADMIN"} or USER | 200 profile |
| PATCH /admin/users/{id}/status | ADMIN bearer | {"status":"DISABLED"} or ACTIVE | 200 profile |

Example access (the nested user is also the profile response):
```json
{"accessToken":"<JWT>","tokenType":"Bearer","expiresIn":600,"user":{"id":"b30e1cf7-b7f1-4738-992f-f7a1e0e521fe","email":"dev@example.org","displayName":"Dev","role":"USER","status":"ACTIVE","createdAt":"2026-12-22T12:00:00Z","updatedAt":"2026-12-22T12:00:00Z","lastLogin":"2026-12-22T12:01:00Z"}}
```
lastLogin is null before login. Names must be nonblank, max 80. Submit a valid email without surrounding spaces (254 max); stored and compared lowercase using Locale.ROOT. Passwords: nonblank, 12+ Unicode code points, ≤72 UTF-8 bytes, no NUL, no trimming. Registration always creates ACTIVE USER. No email update.

Example error: `{"status":401,"error":"Unauthorized","code":"INVALID_CREDENTIALS","message":"INVALID_CREDENTIALS","path":"/api/v1/auth/login","timestamp":"2026-12-22T12:03:00.000Z"}`.
400 VALIDATION_FAILED; 401 INVALID_CREDENTIALS (unknown or wrong), ACCOUNT_DISABLED after correct password, UNAUTHORIZED, INVALID_TOKEN, ACCESS_TOKEN_EXPIRED or REFRESH_TOKEN_EXPIRED/REVOKED/REUSED; 403 ACCESS_DENIED; 404 USER_NOT_FOUND; 409 LAST_ACTIVE_ADMIN; 429 RATE_LIMIT_EXCEEDED and Retry-After seconds.

## Click reports

`GET /api/v1/urls/{code}/analytics/report?from=2026-12-10&to=2026-12-11`
requires the link's `X-Management-Token`. Both ISO dates are required, inclusive,
and must fall within today and the preceding 29 UTC calendar days. Example:

```json
{"from":"2026-12-10","to":"2026-12-11","totalClicks":2,"days":[{"day":"2026-12-10","clicks":0},{"day":"2026-12-11","clicks":2}]}
```

The total covers the selected dates. Days without visits appear with zero.
Invalid ranges or malformed dates return 400; invalid ownership returns 403;
unknown codes return 404. The existing sparse daily analytics endpoint remains available.

For the same response across all current workspace links, call
`GET /api/v1/workspaces/me/analytics/report?from=2026-12-10&to=2026-12-11`
with only `X-Workspace-Key` (403 if missing or invalid). The same UTC date
limits apply. Empty directories return zeroes. Adding a link includes its
retained clicks even before attachment; removing it excludes its entire history.
Anyone holding the workspace key can read these aggregate totals.

### Top links

`GET /api/v1/workspaces/me/analytics/top-links?from=2026-12-10&to=2026-12-11&limit=10`
accepts an owner or analytics key in `X-Workspace-Key` (403 otherwise).
Use the same inclusive UTC dates and current membership rules as the workspace
report. Invalid dates or a limit outside 1–50 return 400. The default is 10.

Example 200: `[{"shortCode":"@docs","clicks":12},{"shortCode":"abc","clicks":4}]`.
Only links visited in the selected period appear, highest count first, then
short code ascending for ties. No visits returns `[]`. Sharing analytics
therefore exposes visited short codes, which readers can follow like any visitor.

## Read-only workspace analytics

Use the **owner** `X-Workspace-Key` at `/api/v1/workspaces/me/analytics-key`:

| Method | Result |
| --- | --- |
| GET | 200 `{"enabled":false}` until a key is issued. Never returns a secret. |
| POST | 200 `{"analyticsKey":"read_..."}` shown once. Replaces any previous analytics key. |
| DELETE | 204 even if already revoked. |

Send the returned analytics key instead of the owner key in `X-Workspace-Key`
on workspace analytics GET requests. Treat it as a secret. It cannot list
destinations, create or manage links, or administer the workspace. Missing,
invalid or insufficient credentials return 403. Owner key rotation and workspace
deletion also revoke analytics access. Existing workspaces start with sharing off.

## Owner workspaces

### Account routes and permissions

Use /api/v1/workspaces as W, W/{id} as D and D/links/{code} as L.
Use numeric IDs returned by the server. All routes below require an active USER or ADMIN bearer;
D and L require ownership and current membership. No request body unless shown.
Summary example: `{"id":42,"name":"Campaign","keyEnabled":false,"analyticsEnabled":false}`.
A detail is `{"shortCode":"@sale","originalUrl":"https://example.org/sale","expirationDate":null,"clickCount":0}`.

| Method and route | Request | Success |
|---|---|---|
| POST W | {"name":"Campaign"} | 201 summary; both keys initially off |
| GET W | ?page=0&size=25 (1–100) | 200 summary array, newest ID first |
| POST W/claim | also X-Workspace-Key: full legacy key | 200 summary; retains both keys |
| GET D | — | 200 summary |
| PATCH D | {"name":"Spring"} | 200 summary |
| DELETE D | — | 204 delete directory and keys, detach links |
| GET D/key or D/analytics-key | — | 200 {"enabled":false} |
| POST D/key | — | 200 {"workspaceKey":"<once>"}; revokes both old keys |
| POST D/analytics-key | — | 200 {"analyticsKey":"read_<once>"}; replaces reader |
| DELETE D/key or D/analytics-key | — | 204 revoke both or just reader respectively |
| GET D/links | ?beforeId=101 (optional, positive) | 200 up to 50 newest first, e.g. [{"id":98,"shortCode":"@sale","originalUrl":"https://example.org/sale"}] |
| POST D/links | {"originalUrl":"https://example.org/sale","alias":"sale"}; alias and future expirationDate optional | 201 detail + X-Management-Token once |
| GET L | — | 200 detail |
| PATCH L | {"originalUrl":"https://example.org/new","clearExpiration":true} or {"expirationDate":"2030-01-01T00:00:00Z"} | 200 detail; moderation unchanged |
| DELETE L | — | 204 delete link and daily buckets, retain alias reservation |
| POST L/management-token | — | 204 replacement X-Management-Token once |
| GET L/analytics | — | 200 sparse [{"day":"2026-12-22","clicks":1}] |
| GET L/analytics/report or D/analytics/report | ?from=2026-12-22&to=2026-12-22 | 200 {"from":"2026-12-22","to":"2026-12-22","totalClicks":1,"days":[{"day":"2026-12-22","clicks":1}]} |
| GET D/analytics/top-links | same dates and optional limit=10 (1–50) | 200 [{"shortCode":"@sale","clicks":1}] |

Names: nonblank, max 80. Both dates required within last 30 UTC days; ranking and retention as above.
400 validation, WORKSPACE_CONTEXT_REQUIRED (bearer on /me) or CONFLICTING_CREDENTIALS;
401 missing/invalid bearer; 403 INVALID_WORKSPACE_CREDENTIALS; 404 WORKSPACE_NOT_FOUND / LINK_NOT_FOUND
also for foreign resources; 409 WORKSPACE_ALREADY_CLAIMED or duplicate destination/alias; 429 shared
WRITES_PER_MINUTE on create/claim/link creation. Empty lists are [].
Public GET /api/v1/urls/{code} omits clickCount during membership. Directory deletion retains redirects,
independent link credentials, daily history under normal retention and public standalone details including count.
No destination changes on directory deletion, so warm redirect entries remain valid.

| Resource | Accepted authority |
|---|---|
| Redirect, public preview, report abuse, standalone creation, bodyless W creation | anonymous |
| Profile and logout-all | active bearer |
| Account administration | ADMIN bearer only |
| W and D including owner links and reports | account bearer, own data only |
| Claim | account bearer AND full unclaimed key |
| /workspaces/me directory, delete, rotate and analytics-key; POST /urls into directory | full X-Workspace-Key |
| /workspaces/me/links/{code} attach/detach | full key AND X-Management-Token |
| /workspaces/me/analytics/report and top-links | full or read-only key |
| /urls/{code} edit/delete, token rotation, private analytics | individual X-Management-Token |
| Moderation queue and decisions | X-Moderator-Token only |

Do not combine credential headers except the two AND cases. A refresh cookie is used only for
refresh/logout. Keys remain independent capabilities, including after account disablement; revoke
them separately. Attaching a link delegates editing, deletion and token rotation to the current or
future account owner. Attach only to a trusted directory. Moderation remains platform-only.

### Legacy key clients

Legacy `PATCH /api/v1/urls/{code}` is disabled by default: even a valid
management token receives 403 `REGISTRATION_REQUIRED_FOR_PREMIUM_FEATURE`
unless the operator explicitly enables `app.legacy-token-edits=true`. The
successful token PATCH examples below assume that opt-in. No switch is needed
for token analytics, deletion or rotation.

Create a private link directory with `POST /api/v1/workspaces` (no body).
The 201 response is `{"workspaceKey":"..."}`. Store the key as a secret; there
is no login or lost-key recovery. Creation shares the per-client write quota
(429 with Retry-After). Responses must not be cached.

Send `X-Workspace-Key` on `POST /api/v1/urls` to include the new link in
your directory. Omitting the header still creates a standalone link. An
invalid key returns 403 without creating a link. Keep the separate
`X-Management-Token` from creation for edits, analytics and deletion.

With the workspace key, call `GET /api/v1/workspaces/me/links` for up to 50
entries, newest ID first: `[{"id":12,"shortCode":"@docs","originalUrl":"https://example.org/docs"}]`.
Pass the last ID as `?beforeId=12` for the next page; an empty array means done.
`POST /api/v1/workspaces/me/key` returns a replacement key (200), immediately
revoking the old one. `DELETE /api/v1/workspaces/me` returns 204 and removes
the directory; existing redirects and their individual management tokens survive.
These three routes return 403 for missing or invalid keys.

### Existing links

Send both `X-Workspace-Key` and `X-Management-Token`, with no body, to
`/api/v1/workspaces/me/links/{code}` (for example, `/api/v1/workspaces/me/links/@docs`).
Use PUT to add an existing link or DELETE to remove it from this directory.
Both return 204, including retries. DELETE leaves other directories, redirects,
click history and management tokens intact. PUT returns 409 if another directory
owns the membership; detach there first. Invalid credentials return 403;
an unknown code with a valid workspace key returns 404.

For a separately deployed Angular client, set `APP_CORS_ORIGIN` in production
to its exact HTTPS origin without a trailing slash. Leaving it empty enables
same-origin use only. Browser clients can read both `X-Management-Token` and
`Retry-After`. Keep moderator credentials out of public client bundles.

Run `mvn spring-boot:run`. The default public address is `http://localhost:7070`;
set `APP_BASE_URL` to the public origin when deploying. Keep the H2 `data/`
directory on persistent storage. Run the integration tests with `mvn test`.

| Request | Result |
| --- | --- |
| POST /api/v1/urls | Creates a short link (201). Save the response header `X-Management-Token`; it is returned only once. |
| GET /{code} | Redirects (302) and increments the click count. An expired link returns 410. |
| HEAD /{code} | Returns the redirect location and checks expiry and moderation without counting a click. |
| GET /api/v1/urls/{code} | Returns the destination, expiration and click count without counting a visit. |
| DELETE /api/v1/urls/{code} | Requires the current token in `X-Management-Token`. Returns 204 on success, 403 for an invalid token, or 404 for an unknown code. |
| POST /api/v1/urls/{code}/management-token | Send the current `X-Management-Token`. On 204, save the replacement from the same response header; the previous token stops working immediately. There is no recovery if the replacement is lost. |
| PATCH /api/v1/urls/{code} | Requires `X-Management-Token`. Changes the destination with `originalUrl`, sets a future `expirationDate`, or removes the expiry with `"clearExpiration":true`. Returns the updated link (200), 400 for an empty or invalid change, 403, 404, or 409 when the destination is already shortened. The short code, click count and moderation state are kept. |

Example creation body: `{"originalUrl":"https://example.org/guide","alias":"guide"}`.
This produces `/@guide`. Omit `alias` for an automatically generated code.
Aliases accept 3–40 lowercase letters, digits and hyphens, starting with a letter or digit.
For personal creation only, `expirationDate` also accepts a future ISO timestamp with a timezone.
Duplicate destinations or aliases return 409. Destinations must be absolute HTTP(S)
URLs without embedded credentials and can contain up to 2048 characters.
Create and edit return 400 for destinations on the configured public origin,
so a short link cannot be pointed back at itself or chained to another local link.

Links created before management tokens were introduced remain readable. They cannot
be deleted through the public API; an administrator must manage those records.
Before upgrading an existing H2 database, back it up and resolve any duplicate
original URLs so the unique constraint can be applied.

Anonymous creation and abuse reports share a quota of 30 POST attempts per
client address per calendar minute. Set `WRITES_PER_MINUTE` to change it.
A rejected request returns 429 and a `Retry-After` duration in seconds.
The quota is local to one process, resets on restart, and uses the servlet
remote address. Behind a proxy, configure quotas at the trusted edge; otherwise
clients behind that proxy can share one allowance.

Report a link with `POST /api/v1/urls/{code}/reports`. Multiple reports create
one pending item. Reporting does not disable the link. Configure a random
`MODERATOR_TOKEN` in the server environment and use HTTPS. With the token in
the `X-Moderator-Token` header, list pending codes using
`GET /api/v1/moderation/reports?page=0` (50 per page). Review with
`PUT /api/v1/moderation/links/{code}?disabled=true`; use `false` to dismiss
or restore. Disabled redirects return 410 without recording clicks. With no
configured token, moderator operations are unavailable.

For a decision based on an inspected destination, send the JSON body
`{"expectedDestination":"https://example.org/guide"}` with the review PUT.
Use the exact `originalUrl` from link details. If it has changed, the server
returns 409 without changing state or recording a decision. Read the current
details and review them before retrying. Omitting the body applies the decision
to the short code regardless of its current destination.

Before a decision, use `GET /api/v1/moderation/links/{code}` with the moderator
header to read `originalUrl`, `state` (ACTIVE, REPORTED or DISABLED),
`expirationDate` and `clickCount`. This lookup never follows the destination
or counts a visit and works for disabled and expired links.

Moderators can read decision history at `GET /api/v1/moderation/decisions`
using the same moderator header. Each page contains up to 50 decisions, highest
ID first. Pass the last returned ID as `?beforeId=...` for the next page; an
empty array ends the traversal. Records contain decision ID, internal link ID,
previous and next state, and decision time. They remain available after owner
deletion. The shared moderator credential cannot identify individual reviewers.

Custom aliases remain reserved after deletion. Migration reserves existing aliases;
aliases deleted before the upgrade cannot be recovered from the live database.

Use `GET /api/v1/urls/{code}/analytics` with `X-Management-Token` to get daily
GET redirect totals for the last 30 UTC calendar days, ordered oldest first.
Only days with clicks appear, for example `[{"day":"2026-12-02","clicks":12}]`.
Counts start at upgrade, include bots, and do not identify unique visitors.
HEAD requests, expired redirects and disabled redirects do not count.
Deleting the link removes its daily counts.
