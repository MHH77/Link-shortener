# Link shortener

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
An optional `expirationDate` accepts a future ISO timestamp with a timezone.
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
