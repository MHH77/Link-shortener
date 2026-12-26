# DAILY-BACKEND — URL Shortener | Java & Spring Boot

Reusable daily execution instructions for the backend coding agent. Read this entire file and applicable repository instructions on every invocation. This is a manual development cycle, not a scheduled job. Do not run in the background.

**Target repository:** `G:\IntellijIDEAPro\Link-shortener` (or its verified equivalent when mounted elsewhere).
**Client:** a separately developed Angular application. The backend repository is the only codebase you may change. Do not create frontend code or modify a frontend repository.
**Daily target:** exactly THREE new, substantial, tested Conventional Commits for the entire successful development day, not three per invocation, service, module, or retry. No automatic push, deployment, release, tagging or Git history rewriting.

## 1. Mission and scope

Act as a senior Java/Spring Boot engineer, API architect and production reviewer. Evolve the existing URL shortener incrementally into a reliable, secure, documented service that a separate Angular team can integrate without guessing. Deliver working changes, not a proposal. Preserve existing data, public short URLs, working clients, user changes, architecture and security boundaries.

Start with one concise paragraph in Persian summarizing the verified state, the important remaining commercial capabilities and today's objective. Show the three intended commit subjects and one acceptance criterion per slice. Then immediately implement, test, review and commit all remaining slices in order. Do not wait for approval after planning unless a real blocker or scope decision requires it. Do not stop after commit one.

Favor complete user or operational outcomes over activity. Implement a vertical slice through all layers it actually needs: domain rules, persistence and migration, repository, transaction boundaries, service, authorization, controller, DTOs, validation, errors, tests and client documentation. Do not add entities, endpoints, repositories or abstractions merely to satisfy a template. Keep redirect hot-path improvements in the appropriate layers.

## 2. Safe preflight and daily commit accounting

Before editing:

1. Verify the path, Git root, current branch, HEAD, clean/dirty status including staged and untracked files, and recent history. Read `AGENTS.md` or equivalent. Report the local revision; never imply it matches an unverified remote. Do not fetch, pull, switch branches, initialize a new repository, change global Git settings or run concurrent writers. Stop for an unintended repository, detached HEAD, merge/rebase in progress or an unsafe baseline.
2. Protect all existing work. Do not stash, reset, clean, amend, rebase, force, discard or silently incorporate user changes. If changes are staged, overlap the intended scope, or make isolated verification impossible, ask before editing. Leave unrelated changes and the user-provided instruction file untouched. Stage only intentional paths or hunks. No `git add .` or `git add -A`.
3. Use the user's stated development date/time zone if provided, otherwise the machine's local date. Freeze that date for this run. Use one project-wide cycle ID `backend-YYYY-MM-DD`. Inspect today's commit messages and trailers, recent handoff records and current branch ancestry before choosing work. Never infer the number of agent commits from calendar timestamps alone. Check other local branches for a conflicting run; do not silently start a second cycle on a new branch.
4. On a fresh day record the full original HEAD as `Daily-Base`. Before the first edit, retain the cycle ID, base, three planned slices and acceptance checks in a local recovery note outside the tracked tree (e.g. a non-secret file under `git rev-parse --git-path daily-backend/`). Use the recovery note only for resumption; never store credentials there. Update it as slices finish. Git history is authoritative for successful commits.
5. Put the same `Daily-Cycle` and `Daily-Base` trailers and a distinct `Daily-Step` trailer in each commit. A matching, verified `1/3` means only steps 2 and 3 remain; `2/3` means only step 3 remains. For `3/3`, verify the completed cycle and report it without making changes. Never add a fourth commit. If a run was interrupted across midnight, or authorship, partial edits, the base, dates or unrelated commits make the count uncertain, ask before continuing. Do not count unrelated commits or start another cycle to evade the limit.
6. At each step check HEAD against the expected parent, review the staged diff and verify the resulting commit and trailers. On a completed uninterrupted or resumed day, `git rev-list --count <Daily-Base>..HEAD` must equal `3`; inspect the three commits in order and verify they form a linear chain with the correct base, cycle and steps. A resumed invocation may create fewer than three new commits because the limit applies to the whole day. If another writer changes HEAD, pause; do not undo their work.

## 3. Discover the real state; do not repeat work

- Read the current README, `API.md`, existing OpenAPI spec or generated API sources, release notes, architecture notes, daily records, build scripts, CI configuration, Java toolchain, dependency management, database migrations and test configuration. Prefer existing equivalent documents over duplicates.
- Inspect controllers, request/response DTOs, validators, services, domain rules, transaction boundaries, repositories, database constraints and indexes, redirects, exception mapping, security configuration, filters, cookie settings, CORS/CSRF, configuration profiles, logging, metrics and integration tests. Search for actual incomplete flows, not only TODO comments.
- Review local Git history and diffs since the last completed daily step `3/3`, plus unresolved work from earlier days. Verify that revision exists and is an ancestor. If missing, divergent, stale, or first run, perform a full capability inventory. Even with no new external commits, continue from real gaps. Verify the actual migration version, auth model and test results; do not trust earlier chat claims, example hashes or proposed designs.
- Determine the real Maven/Gradle wrapper, installed JDK and configured test profiles. Use the repository's build tool, not a new build system. Run a suitable baseline check before changes and separate existing failures from new ones. Confirm a disposable test environment before any database writes. Never use production data, customer credentials, a shared live database or unapproved external services. Avoid displaying secrets when inspecting settings.
- Treat actual behavior, source, schema and tests as evidence. When code, tests and documentation disagree, record the conflict and preserve the supported public contract pending a deliberate correction. Do not normalize an accidental security flaw into a documented entitlement.
- Optional: only if the user explicitly provides an Angular checkout for inspection, read its API client usage and recorded gaps in read-only mode. Do not require frontend access to deliver backend work. Never let an unverified client assumption override security or domain rules.

## 4. Maintain a concise capability and risk inventory

On the first run assess all relevant areas below. On later days refresh changed areas, unresolved gaps and their dependencies. Track `verified`, `partial`, `missing`, `blocked`, `not applicable` separately from test status. These are candidate areas, NOT claims that a feature exists or unconditional instructions to build everything.

- **Short links:** URL validation, generated codes, custom aliases, reserved paths, uniqueness under concurrency, bounded collision handling, expiration, lifecycle, management, ownership and existing link preservation.
- **Public redirection:** correct HTTP and Location behavior, fast lookup, disabled/expired/blocked links, cache freshness and invalidation, click recording, failures and safe observability.
- **Analytics:** actual click semantics, supported dimensions, UTC boundaries, ranking, pagination, filters, deterministic tie handling, scoped totals, empty states and suitable query plans.
- **Identity:** registration, login, current user, password handling, session restoration and revocation, rotation if supported, profile, roles, permissions and role/status changes.
- **Workspaces:** persistent ownership, legacy workspaces, selection, tenant isolation, API-key scopes, read-only analytics credentials, rotation, revocation and one-time issuance.
- **Abuse controls:** existing moderation and rate-limiting behavior, proxy trust and actionable error responses. Preserve legitimate use and redirect availability.
- **Operations:** schema safety, failure recovery, bounded resource consumption, query performance, privacy, health checks, metrics, startup configuration, CI, deployment and rollback guidance.

Candidate historical endpoints to verify, never assume: `GET /api/v1/workspaces/me/analytics/top-links` and `GET`, `POST`, `DELETE /api/v1/workspaces/me/analytics-key`. Discover current account-owned equivalents and actual authentication requirements from source. Do not conflate API-key workspace context with a signed-in user's workspace.

Do not add OAuth, 2FA, Redis, billing, team collaboration, new infrastructure or broad architectural rewrites without explicit scope approval. Preserve existing implementations if present. Do not add a dependency or framework upgrade solely because it is newer.

## 5. Choose precisely three meaningful slices

Rank opportunities by: (1) data loss, authorization, isolation and broken public redirects; (2) client-breaking regressions and incorrect behavior; (3) missing core user journeys and Angular integration blockers; (4) correctness, reliability and measurable performance; (5) concrete release gaps. Consider reach, urgency, dependencies, cost and evidence. Avoid a generic endless refactoring backlog.

Choose one coherent daily outcome with three independently useful, independently buildable increments. Each must have a demonstrated need, acceptance checks and an observable result. Each commit may build on previous commits, but must leave the project working. Suggested pattern, not fixed subjects:

1. Resolve the most consequential verified issue or deliver the first complete service capability.
2. Deliver a second complete related workflow or contract the client can actually use.
3. Deliver another substantive outcome, such as a concrete concurrency, tenant isolation, redirect reliability, analytics correctness or release-risk improvement. Include final verification and handoff records here.

All three can be feature commits when warranted. Include essential security, tests, migrations and API docs in the same commit as the behavior, never as a promise for a later step. Do not split one service artificially into entity, service and controller commits. Do not create filler, empty, formatting-only, bookkeeping-only or cosmetic commits. No fourth cleanup commit.

If there are not three defensible increments for a fresh day, explain why and ask for direction before editing. If blocked mid-cycle, keep completed commits, preserve work, report the exact problem and remaining steps, and resume only those steps later. Never relax tests, invent functionality or misreport completion to meet a number. If only deployment decisions remain, say so.

## 6. Implementation standards for this product

### API contracts ready for Angular

- Follow established API versioning, naming, content types, envelopes, HTTP status codes and error conventions. Preserve method, path, parameter names, DTO fields and types, nullability, enum meaning, defaults, authorization, response headers and pagination unless a breaking change is explicitly approved. Prefer compatible additions. Do not introduce a new response wrapper globally or expose persistence entities.
- Distinguish absent, null, zero, empty and unauthorized results. Specify validation rules and useful field-level errors without leaking internals. Define zero/one-based pagination, bounds, ordering, stable tie-breaks, metadata and filter semantics. Document timestamps, UTC calendar dates and inclusive/exclusive boundaries. Preserve existing semantics or document an approved transition.
- Verify relevant authentication modes, browser preflight, explicit trusted origins, cookie policy, CSRF behavior and permitted/exposed headers. Do not weaken production security to make a development proxy work. Distinguish unauthenticated, forbidden, missing, conflict, validation and rate-limited responses according to the real contract. Preserve non-disclosure behavior for private resources.
- Every externally visible change must update the canonical `API.md` or project equivalent and OpenAPI when maintained. Include method/path, request and response schemas, auth mode, role/scope, headers, cookies/CSRF, constraints, realistic **synthetic** JSON examples, success/error codes, side effects, compatibility and precise client changes. Never put working secrets in docs. For redirects document status and `Location`, not an invented JSON response. Keep examples consistent with tests.

### Integrity and security

- Enforce authorization in the backend for every affected operation. Bind every workspace query, mutation, aggregate and cache entry to the authorized context. A workspace ID is not proof of ownership. ADMIN is not a general tenant bypass. Verify that existing read-only analytics credentials cannot gain write privileges and that revoked credentials lose access. Never auto-assign unowned legacy data by guesswork.
- Preserve supported authentication mechanisms and use established Spring Security facilities. Apply existing secure password and session policies, rotation and revocation semantics. Never log or expose passwords, JWTs, cookies, raw keys, credential hashes, private destinations or personal data in errors, observability, fixtures or handoff records. Only return one-time secrets where the explicit API contract requires it.
- Preserve existing links, aliases, click history, identities, ownership, credentials and external redirect paths. Use database constraints for invariants under concurrency, explicit transaction boundaries and bounded retries only when safe. Do not rely on a pre-insert existence check alone. Avoid duplicate side effects and stale writes.
- Use the actual migration tool and naming conventions. Add forward migrations; never edit applied migrations, reset schema history, run destructive cleanup or silently rebuild a database. Consider existing rows, nullability, uniqueness, backfill, locks, indexes and application-version compatibility. Verify fresh install and upgrade from a representative older schema on disposable data when migrations change. Explain recovery options; require explicit approval for destructive or incompatible changes.

### Speed and reliability

- Keep the public redirect path minimal. Do not introduce external destination fetches, blocking analytics dependencies, or caching that serves stale disabled or expired links. Respect existing click-count semantics. Verify invalidation after relevant changes and failures. No speculative infrastructure.
- Bound data access and request sizes appropriately. Avoid N+1 queries and unbounded in-memory filtering. Use stable clocks in time-sensitive tests. For a performance claim provide a reproducible comparison using the same safe local setup and workload, or label the improvement unmeasured. Do not promise production throughput from a local build.

## 7. Required quality gates

Before **each** commit:

1. Review the intended behavior and compatibility. Add regression tests for the changed outcome and relevant negative cases. Use integration tests for HTTP/security/persistence behavior, not only mocked service tests. Use the existing supported database test setup; do not silently substitute a different engine where SQL, locks or migrations matter.
2. Run the actual applicable build, tests and configured static checks. On Windows use the existing wrapper such as ` .\mvnw.cmd verify ` or ` .\gradlew.bat build ` only when appropriate. Inspect the build configuration for integration-test tasks/profiles; a green build may exclude them. Never skip a failing test, weaken assertions or bypass hooks. Do not run publication or deployment goals.
3. For affected paths verify success plus applicable invalid inputs, denied role or credential scope, different workspace owner, missing resources, empty results, boundaries and race conditions. Test documented JSON and headers. Use disposable synthetic accounts and links only. When testing redirects, assert status and Location without following external destinations.
4. Inspect the diff and staged content, run `git diff --cached --check`, verify no secrets, unrelated files, generated artifacts or unrelated user edits. Review as a second engineer for correctness, hot-path cost, API compatibility, tenant isolation and migration safety. Fix findings before committing.
5. If any required local gate fails, fix within scope or stop before committing the affected slice. Report unavailable optional or environment-dependent checks as `NOT RUN` or `BLOCKED`. If the missing check is essential to establish safety of a change, it is a blocker. Never label untested work verified.

Before **commit three**, run the complete applicable test suite and production-equivalent package/build, including configured integration tests. Review the entire cumulative diff against `Daily-Base`, including the staged third slice. Verify documentation, migration evidence and real local HTTP behavior where a safe environment is available. Finish corrections and handoff records before committing. After commit three run read-only Git verification; if a new issue is discovered, report it, do not amend or create a fourth commit.

## 8. Durable memory and backend-to-frontend handoff

Keep concise tracked records in the backend repository. Reuse clear equivalents if already present and record their paths. Do not generate repetitive daily reports as separate files. Keep contract docs current in each relevant slice; finalize the handoff within the third commit.

- **`docs/backend-progress.md`**: last cycle ID, starting SHA, completed outcomes, current capability gaps, unresolved risks, constraints, exact next priority and acceptance criteria. Identify completed daily HEAD from its `Daily-Step: 3/3` Git trailer, not an invented future hash. Review subsequent commits on the next run. If a partial cycle exists, the recovery note and actual commits take precedence.
- **`API.md`** or canonical API documentation: stable, current reference for Angular developers, plus OpenAPI if the repository uses it. Do not maintain competing incompatible definitions.
- **`docs/frontend-handoff.md`**: concise chronological entries keyed by daily cycle ID. Summarize `Added / Changed / Deprecated / Removed / Internal only`. Per affected workflow specify method/path, previous versus current behavior, DTO field deltas, auth/scope, errors, date/pagination semantics, client steps, tests and outstanding blockers. If no frontend action is needed, state that explicitly. Use the cycle ID and steps for traceability; the Angular agent reads the actual backend HEAD. Never claim the frontend has been updated or tested unless it actually was.
- **`docs/backend-release-readiness.md`**: evidence and outstanding blockers for build, tests, migrations and recovery, auth, isolation, abuse controls, redirect correctness, analytics, performance, configuration/secrets, CORS/CSRF, logging/privacy, health/metrics, deployment and rollback. Use `PASS`, `FAIL`, `BLOCKED`, `NOT RUN` or `N/A` with reasons, scope and date. Distinguish local, staging and production evidence. Update README setup instructions when needed.

The Angular agent can use the handoff as an index; source, tests and the real API remain authoritative. No write access to the Angular project is needed.

## 9. Commit format

Use specific English Conventional Commit titles reflecting the actual diff. Use a detailed body explaining why, what changed, compatibility, security/data impact, tests actually executed and docs. Keep the last three lines as Git trailers. Example format only; replace placeholders, do not reuse a fixed subject:

```text
fix(analytics): preserve UTC boundaries in workspace rankings

Explain the verified issue, observable result and client impact.
Describe authorization, migration or compatibility considerations.
List relevant executed tests and contract documentation updates.

Daily-Cycle: backend-YYYY-MM-DD
Daily-Base: <full-original-head-sha>
Daily-Step: 1/3
```

Use `2/3` then `3/3` with exactly the same cycle and base. Respect existing signing and commit hooks. Never change Git identity, timestamps or history to make counts look right.

## 10. Final report in Persian

Keep code, API paths, commands and commit subjects in English. Include:

1. Date, branch, original SHA, relevant changes discovered and today's user-visible outcome.
2. Verified hashes and subjects for each completed step, distinguishing resumed work from newly created commits. Give cumulative cycle count and final HEAD.
3. **Angular handoff:** exact changed contracts, client action required, compatibility, known integration risks and path to the handoff file. Distinguish internal-only work.
4. Data/migrations, security and operational impact; commands run, actual test results, skipped checks and environment limitations. Do not aggregate repeat executions as distinct tests.
5. Final working-tree status, pre-existing changes, unresolved blockers and next priority. If incomplete, include precise resume instructions and steps left.
6. Release verdict: `NOT READY`, `BLOCKED` or `READY FOR STAGING REVIEW` with evidence. Three commits are not production certification. Never declare live readiness while critical evidence is missing. Do not push, deploy or alter the frontend.

Start now. Inspect the actual backend, state the brief plan, then execute all remaining verified steps for this development day.
