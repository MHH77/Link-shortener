# Angular authentication and deployment

Use the [endpoint examples](API.md). Register, then log in. For every /auth POST use
`{withCredentials:true,headers:{'X-CSRF-Guard':'1'}}`. This mandatory non-simple header
forces browser preflight across origins; only the configured origin may send it.
There is no readable CSRF token or switch to disable the guard. Use same-site HTTPS
hosts (e.g. app.example.org and api.example.org); Strict cookies won't work cross-site.
Use localhost on both ports in development. The browser stores the host-only HttpOnly
refresh cookie at /api/v1/auth; never copy it to application storage.

Keep accessToken in memory. Send Authorization: Bearer only to this API's protected
routes and POST /api/v1/links for personal creation. Load GET /api/v1/features
without credentials. Show a sign-in prompt for registeredOnly options; omit them
from guest payloads. See API.md for visit verification and dashboard routes. Fetch GET /users/me to restore the profile and show admin controls only for
role ADMIN. The server enforces permissions. On reload or ACCESS_TOKEN_EXPIRED,
POST refresh without bearer. Share one in-flight refresh Observable (shareReplay,
clear on finalize) and coordinate tabs with Web Locks; replay each rejected request
once after success. Never intercept refresh itself or retry it blindly: reuse,
including concurrent refresh, revokes the family and its newest token.
On refresh failure or another authentication 401 clear local state and require login.
POST logout without bearer for this cookie, or logout-all with bearer for all devices;
clear memory on success. Password changes require login again. Show permission errors
for 403, missing/unavailable for 404, resolve conflicts on 409 and honor Retry-After
on 429. Do not refresh on these errors.

## Operator settings

For workspace selection use GET /api/v1/workspaces with bearer. Create with POST
and {"name":"Campaign"} or claim with POST /api/v1/workspaces/claim plus the full
X-Workspace-Key. Keep the selected numeric ID per account; clear it on logout.
Use /api/v1/workspaces/{id}/links and /analytics/... under that ID. Never infer a
default, even for one workspace. On 404 refresh the list. Use a separate interceptor
policy for /workspaces/me and legacy key clients: omit bearer. See [API](API.md)
for the complete matrix. Save per-link management headers securely before deleting
a directory if subsequent standalone management is needed.

### Deployment

- JWT_SECRET: standard Base64 of at least 32 independently random bytes, mandatory in prod;
  inject from a secret manager. Development generates a temporary signing key when omitted.
  JWT_ISSUER=link-shortener, JWT_AUDIENCE=link-api, JWT_SECONDS=600 (1–1800).
  HS256 only. Each bearer checks the active account, role and live session in H2.
  Logout, replay, password, role and status changes invalidate affected access immediately
  on the next request. Changing the signing key alone does not revoke refresh sessions.
- REFRESH_SECONDS=1209600 (greater than JWT_SECONDS, max 7776000), absolute family lifetime.
  V7 uses SHA-256 digests of random 256-bit tokens. Retain consumed rows until expiry.
  Run daily in a maintenance window: `DELETE FROM login_session WHERE expires_at <= CURRENT_TIMESTAMP;`
  (cascades to refresh_token). Protect backups as credentials.
- COOKIE_SECURE defaults false locally and must be true in prod (default there).
  APP_CORS_ORIGIN=http://localhost:4200 locally; in prod set one exact HTTPS origin
  without trailing slash, e.g. https://app.example.org, or leave empty for same-origin.
  AUTH_PER_MINUTE=20 per client IP per instance shared across auth POSTs and password PUT.
- Before exposing traffic, supply INITIAL_ADMIN_EMAIL and INITIAL_ADMIN_PASSWORD together
  via protected environment for one startup. A fresh account is created with BCrypt cost
  12 only if no active administrator exists. An existing email causes startup failure,
  never promotion. Remove both settings after provisioning. All subsequent changes use
  the audited admin API. Never log Authorization, Cookie, Set-Cookie, keys or request bodies.
