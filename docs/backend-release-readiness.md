# Backend release evidence

2026-12-24 · backend-2026-12-24 · local Windows / JDK 17 / Maven 3.8.4

| Gate | Result and scope |
| --- | --- |
| Build and tests | PASS: mvn -o clean verify, executable Spring Boot JAR, 47 tests, none skipped. Baseline 42. No separate static-check profile. |
| Data and recovery | PASS: disposable H2 fresh startup, legacy upgrades and snapshot fixtures. N/A new migration; existing V9 fields, latest V10. |
| Auth and isolation | PASS: owner lock, foreign/missing 404, credential and session suite, workspace isolation, concurrent disjoint edits. |
| Browser and abuse | PASS: MockMvc PATCH preflight and bearer OpenAPI, existing CORS/CSRF, quota and moderation tests. |
| Redirects and analytics | PASS: scheduling, route Location, verification, caps, cache freshness, counters and dashboard integration tests. |
| Local production profile | PASS: ops/Test-PackagedApp.ps1 -Production -Capacity on disposable file H2; missing DB refusal, loopback health, private metrics, redirects and counts at 200 requests each for one and four links, eight workers. Personal edits tested via MockMvc only. |
| Privacy and configuration | PASS locally for password non-disclosure, write-only schema and synthetic configuration. NOT RUN: deployed secret handling, log redaction audit, telemetry retention under load. |
| Staging and production | NOT RUN: hosted CI, actual browser, TLS/proxy quotas, alert delivery, target capacity, deployed backup and rollback. BLOCKED for live release pending operator evidence. |

Follow [release operations](../RELEASE.md). Before rollout back up the closed
database. Roll back UI controls first, then the application to the V10 base;
that build reads existing settings but rejects the new PATCH fields. Avoid
restoring an older snapshot over newer writes. Recheck protected redirects,
launch gates and click totals before returning traffic.
