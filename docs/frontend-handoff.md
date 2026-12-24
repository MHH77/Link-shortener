# Backend to Angular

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
