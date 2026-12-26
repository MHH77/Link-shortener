# Backend to Angular

## backend-2026-12-26

Added three read-only GETs under `/api/v1` for a single personal date picker:

1. `/dashboard/analytics/report`: plot `days[{day,clicks}]`, show period `totalClicks`.
2. `/dashboard/analytics/top-links`: render `[{shortCode,clicks}]` in server order;
   optional `limit` 1–50 (default 10), no pagination. Empty result is `[]`.
3. `/links/{code}/analytics/report`: pass the returned code including `@`.
   Use `clicks` for the exact chart, `observedVisits`, `estimatedUniqueVisitors`
   and `topReferrers[{referrer,visits}]` for independently observed traffic.

Send required inclusive ISO `from` and `to` dates in the last 30 UTC days, owner
USER/ADMIN bearer only. Do not attach workspace credentials or a refresh cookie.
400: correct parameters or mixed credentials; 401: restore session; 404 on
drilldown: refresh ranking (link missing or not owned). See [examples](../API.md#personal-date-range-analytics).
Changed / Deprecated / Removed: no existing HTTP contracts. Internal only: no
redirect, migration or telemetry writer change. Existing clients need no action;
enable the picker after backend rollout. PersonalAnalyticsTest covers HTTP,
ownership, date boundaries, browser preflight and generated OpenAPI. Angular not run.

## backend-2026-12-24

Added optional fields on PATCH /api/v1/links/{code}. Previously creation-only:

1. password (write only) / clearPassword. Never prefill or persist the input.
2. iosUrl / clearIos, androidUrl / clearAndroid, desktopUrl / clearDesktop.
3. activeFrom / clearActiveFrom and expiresAt / clearExpiration. Submit ISO
   instants with offset, UTC inclusive launch and exclusive future expiry.

Changed: missing and foreign codes both return 404 LINK_NOT_FOUND. Send
only dirty fields, true to remove; null is ignored. Refresh GET on the same
path after 200: UrlResponse still uses expirationDate, detail uses expiresAt
and passwordProtected. No pagination changes. Own USER/ADMIN bearer only;
401 reauthenticate, 400 show validation or conflicting changes, 429 honor
Retry-After. See [API](../API.md#personal-edits) and [session flow](../ANGULAR.md).

Deprecated / Removed: none. Internal only: owner-scoped row locking.
PersonalEditTest covers HTTP, concurrency, CORS and generated schema.
Existing clients need no change. Enable new controls after backend rollout;
older servers reject unknown fields. Actual Angular integration not run.
