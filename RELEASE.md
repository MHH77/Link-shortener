# Single-instance release plan

## December 11 redirect cache

Counted GETs use a local Caffeine cache of link IDs and destinations. Set
`app.redirect-cache-size` to bound the number of entries (default 10000).
Entries expire after ten idle minutes. On a hit the lifetime counter update
also checks the code, destination, current expiration and moderation state
in the database. If those checks fail the request discards the entry and
resolves the locked row again. Daily and lifetime counts commit together.
Edits, deletion and moderation decisions explicitly evict entries; correctness
does not depend on eviction timing. HEAD continues to read the database.

The packaged file-H2 smoke run (200 requests per workload, concurrency 8)
recorded zero errors and exact counts: 601.7 requests/s at p95 16.3 ms for
one link, 654.5 requests/s at p95 19.9 ms for four. These local measurements
do not establish a production traffic budget.

## December 11 database gate

Flyway 10.22.0 runs the existing migrations against H2 2.2.224 without the
compatibility warning. Keep the database engine and published migration
checksums unchanged. The file-backed regression restores a closed V4 fixture,
migrates it, validates the history, and reopens it; legacy opt-in baselining
is tested separately. Before live rollout repeat on a verified snapshot of the
deployment database, compare known links and counts, and time the restore.

The current deployment target is one application process with persistent H2
storage. The following are release gates, in dependency order.

## December 9 backend review

The release target remains one Java process on persistent storage. The Angular
team owns UI deployment; the backend owns CORS, token headers and API behavior.
The moderator preview and conditional decision cover the review workflow. CI
now checks counted redirects against the packaged application before archiving it.
A local run of 200 requests at concurrency 8 per workload had zero errors and
exact counts: one link reached 442 requests/s (p95 100 ms); four links reached
653 requests/s (p95 26 ms). These short local runs establish correctness only.

Create and edit reject destinations on the public origin, and normal production
startup refuses a missing database. The next backend step is to resolve
the Flyway/H2 version warning and run the deployment gates below on a restored
copy and on target storage. Release only after the operator records the artifact,
restore time, agreed traffic budget, alert delivery and Angular origin check.

## Backend release sequence — December 5, 2026

1. Link creation and resolution: duplicate responses now omit the existing code;
   GET and HEAD encode Unicode destination paths for HTTP. Keep the existing
   owner and analytics contracts for the separately deployed Angular client.
2. Moderation: use the conditional decision body in `API.md` when reviewing
   an inspected destination. Confirm the responder sees a conflict after an owner edit.
3. Capacity: after `mvn clean verify`, run
   `.\ops\Test-PackagedApp.ps1 -Production -Capacity -Requests 200 -Concurrency 8`.
   This uses a disposable file database in the system temp directory and exercises
   a hot link and four links at fixed concurrency. Each run reports redirect
   errors, requests/second and p95 request time, and checks exact lifetime counts.
   Repeat on the release host with its temp directory on the intended database
   volume. Agree the peak traffic and latency budget before accepting the results.
4. Release decision: resolve the database compatibility warning, rehearse recovery
   from deployment data, verify the hosted artifact and real Angular origin through
   TLS, and drill quota, takedown and alert delivery using the gates below.
   Do not infer launch capacity or recovery time from the local fixture.

## Backend review — December 4, 2026

Keep the existing code generator, alias reservations, owner tokens and redirect
transactions for the single-instance release. The December 3 token rotation is
covered by an API test that also checks continued redirect access. The Angular
team owns the browser application; its deployment consumes the contract in
`API.md`. Backend release work does not require replacing the bundled homepage.

| Priority | Finding | Next step and evidence needed |
| --- | --- | --- |
| P0: database and recovery | Flyway warns that the pinned H2 version exceeds its tested range. The automated legacy migration and snapshot checks use fixtures. | Select a supported version pair after dependency review; migrate a restored deployment copy, restart twice, compare known links, tokens and counts, then time a rollback to the original snapshot. |
| P0: redirect capacity | A counted GET locks its link and writes lifetime and daily counts in one transaction. Concurrent correctness tests do not establish a throughput target. | Agree peak requests/second and p95 latency with operations. Test one popular link and a mixed workload against file H2 on target storage. Record latency, errors and final counts before changing the write path. |
| P0: abuse response | Reports, decisions and backlog metrics exist. The shared moderator secret records state changes but cannot attribute actions to a person. | Assign and drill a responder, verify queue alerts and restoration, and agree decision retention. Require named moderator identities before delegating access across independent responders. |
| P0: deployment and client handoff | Local production smoke checks use loopback and a disposable database. They cannot verify ingress, alert delivery or the deployed Angular origin. | Run hosted CI, deploy its artifact to staging, and exercise create, rotate, edit, quota/retry and delete from the real UI origin. Verify two independent clients have independent write quotas through ingress. |
| Conditional: additional instances | A local quota and file database assume exactly one writer process. | If availability requirements demand replicas, plan shared transactional storage and a shared quota first; repeat concurrent redirect, moderation, recovery and failover checks before scaling. |

The December 4 implementation sets no-store on mutable link responses, exposes
the browser headers needed for ownership and retry, and makes decision history
available to authorized moderators even after link deletion. The local evidence
is a passing 13-test Maven verification and a production-profile JAR smoke test.
Hosted CI, production recovery time and sustained traffic capacity remain open.

## Service scope for the first release

| Step | Service and acceptance condition |
| --- | --- |
| 1. Publish and resolve links | Creation, alias reservation, editable destinations, expiry, GET redirects and uncounted HEAD previews are implemented. Verify a known link through the public hostname. |
| 2. Manage ownership | Token authorization and rotation protect edits, deletion and daily analytics. Verify that a replaced token cannot manage the link and the short URL still resolves. |
| 3. Serve browser clients | Configure the Angular origin and verify create, edit, analytics, rotate and delete through the deployed API with the UI team. |
| 4. Respond to abuse | Quotas, a report queue, takedowns and decision history exist. Assign a responder, publish contact instructions and rehearse disabling and restoring a link. |
| 5. Recover, monitor and deploy | Complete the operational gates below using the same artifact and database version intended for launch. Record results, artifact commit and responsible operator before exposing traffic. |

## Deployment gates

| Next change | Acceptance check |
| --- | --- |
| Rehearse the upgrade on deployment data | Restore a backup to a separate directory and follow the migration procedure below. |
| Verify hosted CI | The Windows workflow must pass on GitHub before releasing; download the JAR from the successful run for the chosen commit. |
| Connect monitoring and load-test | Collect redirect latency, status and 429 counts from private Actuator HTTP metrics and backlog from `links.reports.pending`. Exercise alerts and measure a hot link under expected peak traffic. |
| Establish production operations | Configure TLS, trusted ingress, moderator secret rotation, off-host encrypted backups, retention and a recurring restore drill. Record recovery time and accepted data loss. |
| Introduce account-based moderation if needed | Replace the shared token with roles and record the responsible moderator in a persistent audit history. |
| Review dependencies and assign abuse response | Resolve the Flyway/H2 compatibility warning, review dependency advisories, and assign a moderator and takedown contact before launch. |

Multi-instance deployment is a separate milestone: move both quota enforcement
and persistence to shared services and repeat the concurrency and failure tests.

To reproduce CI locally on Windows with Java 17 and Maven, run
`mvn clean verify` followed by `.\ops\Test-PackagedApp.ps1`. The smoke test
starts the executable JAR on a temporary loopback port with in-memory H2.
It checks health, creates a link, follows the local short path without visiting
the destination, verifies one click, and stops its Java process.

## Adopting an existing H2 database

New installations run Flyway automatically. Hibernate validates the result on
startup. Existing installations without Flyway history deliberately refuse
to start until an operator approves adoption:

1. Stop the old application, take a backup, and restore a rehearsal copy.
2. Verify the copy has the expected legacy URL table (identity primary key,
   unique short code, destination, expiration, click count). Check for duplicate
   destinations with `SELECT original_url, COUNT(*) FROM url GROUP BY original_url HAVING COUNT(*) > 1`.
   Resolve any duplicates explicitly before upgrading; no migration deletes links.
3. Point the new application at the copy with `IFEXISTS=TRUE` in its JDBC URL.
   Set `SPRING_FLYWAY_BASELINEONMIGRATE=true` **only for the first start**.
   Version 1 represents the legacy table. Subsequent migrations retain existing
   tokens, moderation state and counts. Remove the environment override.
4. Restart, verify a known destination, redirect, click count and moderation
   state. Repeat on production only after the rehearsal passes. If a migration
   fails, stop and restore the backup before retrying on a fresh copy.

## Offline H2 recovery on Windows

1. Stop the application cleanly. Prepare an existing destination directory
   outside the repository on protected storage. Use a fresh filename each time.
2. Run the following from the repository root. Store the returned SHA256
   separately from the snapshot.

   ```powershell
   .\ops\Copy-H2Snapshot.ps1 -Mode Backup -Source .\data\link-shortener.mv.db -Destination D:\backups\links-001.mv.db
   ```

3. Restore to a fresh, empty recovery directory using the recorded digest.

   ```powershell
   .\ops\Copy-H2Snapshot.ps1 -Mode Restore -Source D:\backups\links-001.mv.db -Destination D:\recovery\link-shortener.mv.db -ExpectedSha256 $recordedDigest
   ```

4. Start an isolated instance of the same application/H2 version with
   `SPRING_DATASOURCE_URL=jdbc:h2:file:D:/recovery/link-shortener;IFEXISTS=TRUE`.
   Verify a known link, its details, and a controlled redirect before switching
   production traffic. Keep the original database until recovery is accepted.

## Production configuration

Before upgrading, back up the closed H2 database. V7 creates accounts and sessions;
V8 preserves existing workspace keys and leaves ownership unclaimed. Follow
[the account setup guide](ANGULAR.md) for mandatory `JWT_SECRET`, secure cookies,
first administrator provisioning, session cleanup and the tenant handoff.

Set `SPRING_PROFILES_ACTIVE=prod`, `APP_BASE_URL` (HTTPS origin, no trailing slash),
`LINK_DATABASE_URL` (a persistent file H2 JDBC URL), `LINK_DATABASE_PASSWORD`,
and a random `MODERATOR_TOKEN` of at least 32 characters in the service environment.
For an existing database, provision its password before switching the profile.
Normal production startup requires the database file to exist. On a first
installation only, verify the persistent volume and path, set
`LINK_DATABASE_MUST_EXIST=false`, and start the service to initialize the schema.
Remove the override and restart before admitting traffic. If an established
installation reports a missing database, check the mount and restore procedure;
do not enable creation to clear the error.
Run the JAR as a supervised, unprivileged service. Set Caddy's `SHORT_HOST`
to the same public hostname, validate `ops/Caddyfile` on the target host,
and expose only Caddy's ports 80/443. The proxy must directly face clients.
Keep management port 7071 private. Probe `/actuator/health/readiness` locally
and a known HEAD redirect through TLS externally. Run
`.\ops\Test-PackagedApp.ps1 -Production` to exercise the packaged profile
against an isolated file database. Hosted CI, TLS renewal, restore rehearsal,
on-call alert delivery and production capacity still require operator validation.

### Personal links and telemetry

Back up the stopped H2 file before V9/V10. Run one process per database;
write quotas, redirect cache and probe results are local. Keep legacy token
edits off for registered-only access. Configure TELEMETRY_SECRET with a separate
Base64-encoded random 32-byte key to keep visitor estimates stable across restarts.
Without it each restart rotates the key. Counts and UTC totals are transactional;
visitor estimates use a per-link HMAC over IP and user agent. Monitor
click.telemetry.dropped for async queue saturation. The queue is not durable.

Set FAILOVER_HTTPS_HOSTS to comma-separated trusted lowercase hostnames.
Only allowlisted HTTPS targets on port 443 receive HEAD probes without redirects.
First visit uses the primary; subsequent requests refresh cached status after
30 seconds. Transport failures, 404, 410 and 5xx select fallback. Expiration
fallback works without probing. Verify /actuator/health/readiness and liveness
on the private management port. Swagger is disabled in the production profile.
