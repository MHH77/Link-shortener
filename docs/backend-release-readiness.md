# Backend release evidence

## 2026-12-26 · backend-2026-12-26 · local staging-review candidate

| Gate | Result and scope |
| --- | --- |
| Build | PASS: Windows, Maven 3.8.4 / Java 17, `mvn -o clean verify` at base and each step: 47 → 48 → 49 → 51 tests; final suite zero failures, errors or skips. Executable JAR. No separate static analysis profile. |
| Data / recovery | PASS: existing fresh H2 migrations, legacy upgrade and disposable snapshot fixtures. N/A new migration: reports read V4/V9/V10 tables; no data conversion or redirect write changes. |
| Isolation / privacy | PASS: bearer-only reads, mixed credentials rejected, own workspace excluded, foreign/deleted link indistinguishable, ADMIN cannot bypass ownership. Report returns aggregate counts and host labels, not visitor IDs. No changes to secret storage or logging. |
| Browser / abuse | PASS locally: trusted-origin GET preflight, generated bearer OpenAPI, existing CSRF, quota and moderation tests. NOT RUN: actual Angular client or ingress controls. |
| Analytics / redirects | PASS: retained UTC boundaries, zero fill, ranking ties, midnight cutoff for observations. `ops/Test-PackagedApp.ps1 -Production -Capacity` exercised all three endpoints over HTTP with a counted 302 on disposable file H2. |
| Operations | PASS locally: missing-database startup refusal, private metrics, health and exact redirect totals, 200 requests each on one/four links, eight workers, zero errors. NOT RUN: sustained analytics load, target-host latency, deployed logs/secrets, alert delivery and recovery timing. |
| Rollback / release | READY FOR STAGING REVIEW only. Disable new UI calls before rolling back to the daily base JAR on V10; no database restore needed for these read-only additions. Hosted CI, TLS/origin, backup rehearsal and capacity agreement still block live rollout. |

## Prior evidence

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
