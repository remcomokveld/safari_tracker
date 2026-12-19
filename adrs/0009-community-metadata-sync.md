# 0009: Development community metadata server and durable sync

- Date: 2026-12-16
- Status: Accepted
- Implementation: First metadata milestone implemented; photos, confirmations, production authentication and deployment remain later work.

## Context

ADRs 0001, 0002, 0004 and 0008 require local-first saving, species-based visibility, observation timestamps and interruption-safe retries. The first milestone needs a runnable local backend without expanding into account or photo infrastructure.

## Decision

Use Kotlin/JVM and Ktor for the development server and HTTP client, with SQLite for server persistence and SQLDelight for Android storage. The pure JVM `community` module shares protocol models, the public-species catalog and Ktor client between server and Android; the `server` application module uses Ktor Netty and JDBC SQLite. The development server defaults to loopback for local runs; the container explicitly binds to its configured network interface. It is not a production backend.

The initial community schema adds a transactional outgoing metadata snapshot, a community cache and a download cursor/last successful refresh record. New real sightings and their outgoing snapshot commit in one transaction. Only the seven explicit public catalog IDs are eligible on both client and server. Neither names nor a visibility flag can override the catalog. Rhino and all other personal species never enter outgoing work. Demo snapshots use their separate existing store and never enter this path. Existing sightings remain intact and are not backfilled into public records by the initial community schema.

Each outgoing snapshot gets a random UUID once, durably stored until acknowledged. POST /v1/sightings creates an immutable record: identical ID/payload retries acknowledge the same record; a changed payload for an existing ID returns 409. Public UUIDs are independent of local draft operation IDs and drive IDs. A local retry with the same draft operation ID inserts neither a second personal sighting nor a second queue entry.

GET /v1/sightings?after=N&limit=100 returns records ordered by a server-assigned monotonic sequence, plus nextCursor. This cursor tracks receipt order independently of observedAt, so old offline observations arrive incrementally. receivedAt remains distinct. Cache insertion and cursor advancement commit together. A failed or invalid page leaves both unchanged. All timestamps use `kotlin.time.Instant` in Kotlin and ISO 8601 text in HTTP JSON and SQLite, including observation, receipt and cache-refresh times. The existing SQLDelight Instant adapter preserves full fractional-second precision. This is an unreleased protocol/schema change; the initial schema is edited directly without adding a migration. Cached rows are ordered using typed Instants rather than lexical ISO text comparison. Protocol v1 is append-only; edits, deletions, retention and confirmations need future protocol decisions.

AndroidX WorkManager persists network-constrained work across restart, uses exponential retry and runs unique periodic catch-up work (minimum fifteen minutes, subject to Android scheduling). An AndroidX Startup initializer explicitly depends on the application graph and WorkManager initializers, then schedules periodic and immediate work and observes pending work. Unique one-time work uses KEEP to coalesce requests without cancelling active sync. A CoroutineWorker uploads at most 100 snapshots and downloads at most ten pages per pass; remaining uploads request a retry, and further download pages are caught on later runs. Work queued after an active pass takes its snapshot can wait for periodic catch-up. A failure retains its outgoing snapshot and does not prevent other snapshots or downloads from being attempted. Cancellation preserves uncertain work. No UI toggle or prominent sync message is introduced.

## Development configuration and integration

See [server instructions](../server/README.md) for commands and the protocol. Debug builds default to the hosted private-testing HTTPS endpoint and allow a user Gradle property override for local development; release builds have an empty endpoint and do not schedule sync. HTTP is permitted only for loopback/emulator development hosts; other endpoints must use HTTPS. The release endpoint must remain empty until production decisions are made.

Presentation can consume `SafariGraph.safariDataSource.communitySync.cachedFeed()` without network access, and `refreshState()` for cursor/refreshedAt. Cached rows expose public UUID, species ID, coordinates, observedAt and receivedAt. Local sightings remain a separate feed; presentation should account for the author's own public record when merging feeds. The current UI is intentionally unchanged. Application startup wiring and manifests/resources remain outside Compose presentation.

## Limitations and production requirements

Invite-only tester authentication and rate limiting are implemented below. Managed public accounts, publisher attribution, account-scoped idempotency, server database encryption at rest, retention policy and production deployment remain future work. Unauthenticated clients can claim any allowed species; catalog enforcement cannot prove an animal's identity. Do not expose this server publicly or store sensitive production data in it. Its SQLite database and sequence history must be retained together: resetting/replacing a server or changing endpoints needs a future server-identity/cache-reset protocol (never clear personal drive/draft data). Do not point an existing cache at a different/reset server.

The development server has bounded request/page sizes but no operational hardening or migration framework. The client retains rejected/conflicting queue entries and retries them; production needs a durable rejected-work policy and diagnostics. Android can defer work, and force-stop requires reopening the app. Scheduling and actual process-kill behavior require device validation; storage reopen and uncertain acknowledgement are covered in tests. Background sync does not imply offline base maps.

## Validation

All 47 Android feature tests and five Ktor server tests pass with socket integration enabled, and debug/release APK assembly passes. The documented development-server command was smoke-tested on loopback. Validation covers Android storage reopen after uncertain acknowledgement and forced insert failures, exact ISO text storage with nanosecond round trips, atomic cache/cursor rollback, personal-species and demo isolation, server restart and concurrent idempotent publishing, incremental downloads of late observations, malformed timestamp rejection, and real Ktor client/server HTTP integration. Android device work scheduling and actual process-kill/reboot checks remain integration validation work.

## Initialization refinement (2026-12-17)

Use AndroidX Startup and WorkManager for initialization and persistent scheduling. WorkManager owns constraints, retry backoff and coroutine cancellation. This is the initial unreleased implementation; no legacy scheduler cleanup is needed. Production sync remains disabled by its empty endpoint.

## Reference catalogue

[ADR 0010](0010-versioned-park-catalogue.md) adds versioned park/species reference data and an independent refresh within the same quiet worker. It retains the explicit publishing-policy limit and does not change metadata retry or feed-cursor semantics.

## Container packaging

A standalone JVM Gradle entry point under `server-build` reuses the server/community modules and the shared version catalogue without configuring Android, SDK paths or Mapbox credentials. The multi-stage Docker image builds and tests on JDK 17, then runs the application distribution on a non-root Java 17 JRE. Runtime settings are supplied by `BIND_HOST`, `PORT`, `DATABASE_PATH` and optional `CATALOGUE_PATH`; existing positional development arguments remain supported.

The container stores SQLite under `/data`, which must be mounted persistently. It remains a single-instance SQLite deployment. `/health` is a liveness endpoint after startup, not a continuous database-write probe. Local examples publish ports to loopback. Packaging does not establish production authentication, TLS, database availability, backups or tile delivery. Tile hosting waits for the MapLibre workstream.

The Docker image was built and smoke-tested on Linux/ARM64. Verification covers non-root execution, SQLite volume persistence across container replacement, duplicate retry acknowledgements, environment port overrides, catalogue read-only mounts and liveness responses. All 13 server tests and the main Android debug build pass. No registry push or external deployment is included.

## Invite-only deployment access

The current deployment requires a separate random 256-bit bearer token for each invited tester. Operator-only `issue-token` and `revoke-token` commands manage a JSON file containing tester IDs, SHA-256 hashes, enabled flags and optional ISO `expiresAt` timestamps. Tokens are shown once on issuance and are never placed in the server image, release app or server credential file. Personal debug builds can optionally embed a token from user Gradle properties as described below. The file is validated before startup and reread during authentication, so revocation is effective without restarting when its directory is mounted. Invalid/missing configuration fails closed. `/health` remains public; all `/v1` endpoints require authentication.

Ktor limits requests by the authenticated tester identity, with independent 200-upload and 120-download token buckets per minute. The upload burst accommodates the 100-record offline batch. A coarse application-wide 2,000-request/minute API bucket also limits unauthenticated requests before credential-file work. No client-supplied IP/identity header is trusted. These limits are in-process, reset on restart and are appropriate to the current single-instance deployment; they do not replace edge DDoS protection or account/moderation systems.

The debug app adds a separate tester-access launcher screen. It stores endpoint/token and pause/retry state as AES-GCM ciphertext under `noBackupFilesDir`, using an Android Keystore key. Typed ISO retry deadlines survive process recreation. Missing or rejected credentials pause network access while local saves remain durable. An HTTP 401/403 stops the current pass and pauses that credential generation; an HTTP 429 stops the pass, persists the `Retry-After` deadline and uses WorkManager retries without sending requests before that deadline. Credential replacement resumes scheduling and cannot be paused by an older request's response. The release build still has sync disabled and omits the setup screen.

TLS is supplied by the deployment's HTTPS ingress; cleartext bearer traffic is allowed only on local development loopback/emulator endpoints. This is closed-test access control, not public account authentication or proof that a sighting is truthful. Maps, photos and managed-account identity remain separate work.

Access-control validation passes 20 server tests and 55 Android feature tests, debug/release builds and the authenticated Docker smoke test including live revocation. JVM tests verify encrypted file reopen, tamper detection, typed retry deadlines and retention of queued sightings after rejection/throttling. Actual Android Keystore and provisioning-screen behavior remain device QA work.

## Railway private-testing preparation

Use the current Railway TypeScript infrastructure format for a proposed single-instance Docker deployment with a persistent SQLite/credential volume and provider HTTPS ingress. The source remains GitHub `main`; deployment preparation must be integrated before hosting that source. Tile delivery remains deferred. This is testing infrastructure, not a public production rollout.

An optional `TESTER_BOOTSTRAP_JSON` variable contains only operator-generated credential hashes. On first startup it is validated and committed using an atomic, non-overwriting hard link on the persistent filesystem. Existing files, including revoked credentials, always win. Remove the variable after provisioning and manage subsequent access with the existing operator commands against the volume. No bearer token belongs in configuration or source control.

Railway's root-owned runtime mounts require a brief root entrypoint: prepare only the `/data` directory, then drop to UID/GID 10001 before starting the JVM. The image still defaults to non-root elsewhere. Portable Docker builds omit provider-specific BuildKit cache-mount identifiers. Local tests cover bootstrap validation/concurrency, privilege dropping, root-owned mount setup and revoked-access persistence across container replacement. Hosted acceptance, billing, backups/restoration and region availability require a connected Railway account; local configuration validation does not establish them. See [.railway/README.md](../.railway/README.md).

## Hosted debug app configuration

The shared Ktor client uses the OkHttp engine on Android and JVM. Android debug builds have per-domain network security rules for local HTTP development; certificate validation must include the hostname. CIO's hostname-unaware trust-manager call failed before hosted requests reached the server. OkHttp uses platform TLS validation without custom trust managers or hostname-verification overrides. Existing authentication, timeouts, redirect policy and durable sync behavior are retained.

The private-testing server is available at `https://safari-community-testing.up.railway.app`. Debug app builds use that endpoint by default, with `SAFARI_COMMUNITY_BASE_URL` as a user Gradle override. Optional `SAFARI_COMMUNITY_TESTER_TOKEN` provisions encrypted device credentials once from a personal debug build. This deliberately embeds the individual token in that debug APK and generated build files; those artifacts must remain private. Tokens remain outside source control and release APKs. Without a token property, manual tester access remains available.

Provisioning runs asynchronously through the existing Startup initialization. An atomic repository operation seeds only absent credentials and preserves manual settings, credential generation, paused access and retry deadlines. A marker under `noBackupFilesDir` records completed provisioning, so clearing access remains effective across relaunches. No personal data, drafts, drive history or demo state is reset. Runtime sync still uses the durable access repository and existing WorkManager path. Release builds omit the provisioning implementation and token field and retain their empty sync endpoint.
