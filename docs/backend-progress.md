# Backend progress

Latest: backend-2026-12-26 on main, starting at e6189ca55e1bfaf720fb8eb92b4d58a53e368206.
Locate the completed HEAD by this cycle's `Daily-Step: 3/3` trailer. Delivered
personal UTC trend, deterministic period ranking, and link-level click/referral
drilldown. Historical context: backend-2026-12-24 began at 84034b1ec5fe93378c9582e45ed090554aad459b.
That earlier cycle shipped owner-only password, per-device routing and schedule
edits on existing personal codes. See [contracts](../API.md#personal-date-range-analytics), [handoff](frontend-handoff.md)
and [evidence](backend-release-readiness.md).

Inventory (capability scope, not a release verdict):

- Verified: alias reservation, conditional legacy cache hits, capped visits,
  moderation, daily UTC reports/rankings, session rotation/replay, workspace
  claims, delegated reader revocation and separate bearer/key contexts.
- Partial: telemetry is lossy; breakdown queries scan retained visits.
  Quotas are process-local. H2 deployment is single-instance. BCrypt
  rotation holds the link lock; edit contention has not been benchmarked.
- Verified: personal date-range reports use account ownership; workspace
  membership never confers access to personal analytics. V10 unchanged.
- Missing: representative file-H2 analytics load evidence alongside redirect traffic.
- Blocked: deployed origin, ingress quotas, recovery timing and target SLOs.
  N/A: multi-node operation for this release.

Next: measure reporting cost with a disposable, high-volume personal account.
Capture query plans and p95 report/redirect latency with and without report
traffic on the same storage; verify exact counters and no cross-owner rows
before proposing indexes, read quotas or preaggregation. Legacy token PATCH
remains default-off; API.md now distinguishes the opt-in behavior.
