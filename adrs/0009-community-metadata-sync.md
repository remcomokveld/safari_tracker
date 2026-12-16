# 0009: Development community metadata server and durable sync

- Date: 2026-12-16
- Status: Accepted
- Implementation: First metadata milestone implemented; photos, confirmations, production authentication and deployment remain later work.

## Context

ADRs 0001, 0002, 0004 and 0008 require local-first saving, species-based visibility, observation timestamps and interruption-safe retries. The first milestone needs a runnable local backend without expanding into account or photo infrastructure.

## Decision

Use a Python standard-library HTTP development server with SQLite and an Android Kotlin client using SQLDelight, Kotlin serialization and HttpURLConnection. This keeps server setup dependency-free and reuses the existing client data stack. The development server binds only to loopback. It is not a production backend.

Schema migration 3 adds a transactional outgoing metadata snapshot, a community cache and a download cursor/last successful refresh record. New real sightings and their outgoing snapshot commit in one transaction. Only the seven explicit public catalog IDs are eligible on both client and server. Neither names nor a visibility flag can override the catalog. Rhino and all other personal species never enter outgoing work. Demo snapshots use their separate existing store and never enter this path. Existing sightings remain intact and are not backfilled into public records by migration.

Each outgoing snapshot gets a random UUID once, durably stored until acknowledged. POST /v1/sightings creates an immutable record: identical ID/payload retries acknowledge the same record; a changed payload for an existing ID returns 409. Public UUIDs are independent of local draft operation IDs and drive IDs. A local retry with the same draft operation ID inserts neither a second personal sighting nor a second queue entry.

GET /v1/sightings?after=N&limit=100 returns records ordered by a server-assigned monotonic sequence, plus nextCursor. This cursor tracks receipt order independently of observedAtMillis, so old offline observations arrive incrementally. receivedAtMillis remains distinct. Cache insertion and cursor advancement commit together. A failed or invalid page leaves both unchanged. Protocol v1 is append-only; edits, deletions, retention and confirmations need future protocol decisions.

Android JobScheduler persists network-constrained jobs across restart, uses exponential retry and runs a periodic catch-up job (minimum fifteen minutes, subject to Android scheduling). Startup and pending-work observation request an immediate job. A pass uploads at most 100 snapshots and downloads at most ten pages; remaining work is caught on later jobs. A failure retains its outgoing snapshot and does not prevent other snapshots or downloads from being attempted. Cancellation preserves uncertain work. No UI toggle or prominent sync message is introduced.

## Development configuration and integration

See [server instructions](../server/README.md) for commands and the protocol. Debug builds use the emulator loopback alias; release builds have an empty endpoint and do not schedule sync. HTTP is permitted only for loopback/emulator development hosts; other endpoints must use HTTPS. The release endpoint must remain empty until production decisions are made.

Presentation can consume `SafariGraph.safariDataSource.communitySync.cachedFeed()` without network access, and `refreshState()` for cursor/refreshedAtMillis. Cached rows expose public UUID, species ID, coordinates, observedAtMillis and receivedAtMillis. Local sightings remain a separate feed; presentation should account for the author's own public record when merging feeds. The current UI is intentionally unchanged. Only application startup wiring and manifests/resources outside Compose presentation are touched.

## Limitations and production requirements

There is no authentication, authorization, attribution, abuse control, rate limiting, account-scoped idempotency, encryption at rest, retention policy or production deployment. Unauthenticated clients can claim any allowed species; catalog enforcement cannot prove an animal's identity. Do not expose this server publicly or store sensitive production data in it. Its SQLite database and sequence history must be retained together: resetting/replacing a server or changing endpoints needs a future server-identity/cache-reset protocol (never clear personal drive/draft data). Do not point an existing cache at a different/reset server.

The development server has bounded request/page sizes but no operational hardening or migration framework. The client retains rejected/conflicting queue entries and retries them; production needs a durable rejected-work policy and diagnostics. Android can defer jobs, and force-stop requires reopening the app. Scheduling and actual process-kill behavior require device validation; storage reopen and uncertain acknowledgement are covered in tests. Background sync does not imply offline base maps.

## Validation

The milestone passes 46 feature JVM tests (including six community tests), three Python server tests, and debug/release APK assembly. An opt-in Kotlin transport test runs against an isolated Python HTTP server. Tests reopen SQLite storage after uncertain acknowledgement and forced insert failures, verify retry deduplication and atomic cache/cursor rollback, preserve migrated history, enforce the complete catalog boundary, and isolate demo logging. Android device job scheduling and actual process-kill/reboot checks remain integration validation work.
