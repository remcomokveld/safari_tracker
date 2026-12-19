# 0016: Foreground transfer execution independent of WorkManager

- Status: Accepted
- Implementation: Implemented. HTTP-enabled feature/server tests, debug/release builds and app lint pass. Native hosted reconnect and app-owned map-request reopen checks pass; active background map transfer and physical-device quota acceptance remain separate.

## Context

The hosted HTTPS correction eventually synced on the user's phone, but WorkManager's retained retry delay made the app appear broken while open. Visible foreground use must not wait for scheduler backoff or quota. The user requires WorkManager to act as entry points to downloads, with transfer execution independent of that scheduler.

## Decision

Use an application-owned transfer coordinator for community sync and required-map preparation. Foreground activity is observed through ProcessLifecycleOwner, independently of individual screens and configuration changes. Entering the foreground starts a transfer pass directly. Explicit requests, credential provisioning/new outbox work and network availability wake foreground execution directly; unfinished/retry work is checked every thirty seconds while foreground. Authentication pauses and server Retry-After deadlines still take precedence.

WorkManager remains the durable, constrained, expedited-with-fallback entry point for requested map preparation and the periodic/immediate background entry point for community sync. A worker calls and awaits the same coordinator, translating its outcome into scheduler success/retry/failure. Background map notification/progress and bounded worker attempts are adapter responsibilities. Workers must not launch detached coroutines and report success before transfers finish: that would lose Android's managed background lifetime.

There is one shared transfer attempt per subsystem. A foreground owner survives worker cancellation/backoff. A background worker keeps execution alive when activities stop. Once neither owner remains, cancellation waits for cleanup before another attempt can own native downloads. The existing native map execution lease, partial identities, bounded sections and provider limits remain in force.

Persist selected map sections and pause/error state in a versioned, atomic app-owned request journal under noBackupFilesDir. Native map storage remains authoritative for actual content and readiness. WorkManager input data is scheduler metadata, not the download journal. Explicit Pause all commits paused intent before cancelling execution and scheduler work; the notification Pause action uses the same command. A paused request does not restart when the app opens or connectivity returns. Completion is conditional on the request generation so an old attempt cannot consume replacement intent.

[ADR 0017](0017-datastore-for-non-database-state.md) implements this journal with typed DataStore, retaining the same pause, generation, atomic-update and no-backup rules.

Community outbox/cache/cursor and credential deadlines retain their existing durable stores. Foreground sync status reflects actual transfer activity/results, so an old queued WorkManager retry cannot override a successful foreground pass. No database migrations or compatibility backfills are introduced. Prepared maps and recorded drives remain separate from scheduling.

## Consequences

This supersedes ADR 0013's WorkManager-owned request intent and exclusive coroutine ownership. Background guarantees remain subject to Android restrictions; foreground requests bypass scheduler delays. A process kill loses active coroutines, while committed requests, partial maps, sightings and cursors survive. Reopening the app directly resumes eligible work; workers can also reopen the journal without any activity.

Tests must cover foreground execution with no worker, joined callers, cancellation during cleanup, foreground/background handoff, acknowledged pause and reopened request/partial storage. Native acceptance must distinguish real hosted requests and actual map-store behavior from JVM fixtures.
