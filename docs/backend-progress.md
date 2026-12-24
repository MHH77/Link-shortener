# Backend progress

backend-2026-12-24 on main, starting at 84034b1ec5fe93378c9582e45ed090554aad459b.
Find the final revision by Daily-Cycle and Daily-Step: 3/3, then inspect
subsequent history before selecting more work. First recorded cycle;
the preceding personal-link and telemetry releases already shipped creation,
verification, dashboard, QR and async breakdowns in source.

Verified locally: owner-only password lifecycle (1), per-device routing (2),
and merged schedule edits (3) on existing personal codes. V10 unchanged.
See [contracts](../API.md#personal-edits), [handoff](frontend-handoff.md)
and [evidence](backend-release-readiness.md).

Inventory (capability scope, not a release verdict):

- Verified: alias reservation, conditional legacy cache hits, capped visits,
  moderation, daily UTC reports/rankings, session rotation/replay, workspace
  claims, delegated reader revocation and separate bearer/key contexts.
- Partial: telemetry is lossy; breakdown queries scan retained visits.
  Quotas are process-local. H2 deployment is single-instance. BCrypt
  rotation holds the link lock; edit contention has not been benchmarked.
- Missing: personal date-range dashboard and top links. Existing workspace
  rankings use workspace membership, not personal ownership.
- Blocked: deployed origin, ingress quotas, recovery timing and target SLOs.
  N/A: multi-node operation for this release.

Next: personal UTC analytics parity. Require own bearer scope, inclusive
last-30-day bounds, zero-filled days and deterministic ties by code. Test
empty accounts, deleted links, foreign accounts and workspace exclusions.
Also reconcile legacy token PATCH documentation with its default-off switch;
do not enable it implicitly.
