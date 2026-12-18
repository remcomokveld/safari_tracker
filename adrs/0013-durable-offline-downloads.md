# 0013: Durable user-requested offline map downloads

- Date: 2026-12-18
- Status: Accepted
- Implementation: Implemented and reviewed through `7d56426` on `codex/durable-offline-downloads`. Debug/release builds and lint pass; 102 feature tests pass and one opt-in test is skipped. WorkManager database reopen, durable cancellation, cold-worker retry with reopened partial storage and native execution ownership are covered. Physical-device background/quota acceptance remains follow-up; feature integration into main is separate.

## Context

The user approved moving Download all and individual required-map downloads into WorkManager so an explicit request can continue after backgrounding or process death. The previous app-owned coroutine queue retains packs but loses the requested continuation when the process exits.

## Decision

Persist the explicit selection of bounded required sections in one unique WorkManager request for the current versioned map plan. Keep existing unfinished work rather than creating parallel queues. Do not enqueue map work on ordinary startup or periodically absent a prior user request. A cold worker opens the application-owned native map store independently of activity/Compose, skips complete usable packs and resumes partial native pack identities sequentially. The native map database remains authoritative for content/readiness; the normal drive/draft database, application ID and sync policy are unchanged.

Use connected-network constraints and exponential retry for interrupted connectivity/platform scheduling. Bound each attempt to eight minutes and retain native progress before yielding/retry. Promote actual download execution with WorkManager foreground dataSync execution and a quiet progress notification with explicit Pause all. Complete-only checks need no foreground notification. Provider region/tile/byte limits, native default concurrency and the identifying User-Agent remain unchanged.

Pause all durably cancels the unique requested work and never deletes packs. Once cancellation is acknowledged, WorkManager must not automatically retry it; only a new explicit Resume action creates a new request. Keep cancellation cleanup and a new worker behind a single repository execution lease, so a cancelled worker finishing native creation/pause cannot overlap a new SDK download owner. Individual controls, removals and runtime reopen respect durable work and the execution lease.

WorkManager persists scheduling, not an uninterruptible execution promise. Android 16 foreground workers consume JobScheduler quota, and Android 15 dataSync foreground execution has a shared six-hour background budget. Constraints, quotas, reboot/force-stop policies and user system Stop can delay/stop execution. Existing prepared maps still permit offline start independently of this scheduler, and active drive/capture saving never depends on download execution.

## Consequences and validation

Expedited follow-up `2c04969` marks explicit download/resume requests expedited with `RUN_AS_NON_EXPEDITED_WORK_REQUEST` quota fallback. The worker supplies the initial foreground callback required before Android 12. Persisted scheduling settings and the Android 11 callback are tested; builds, lint and 103 feature tests pass (one skipped). Existing queued requests keep their settings under unique-work KEEP until an explicit Pause/Resume creates a new request.

This supersedes the process-owned continuation choice in ADR 0011's Download all implementation notes. User-requested pending work may resume automatically after process death; acknowledged Pause all remains cancelled. No new arbitrary areas, ambient prefetch, native download concurrency changes, database migration, provider permission claim or destructive repair is introduced.

Validate unique scheduling, durable selection/cancellation, cold worker startup, native single-owner cancellation cleanup, saved-pack skipping/partial identity, interrupted/retried progress, constraints/connectivity, failure classification, foreground manifest/notification and app-independent offline readiness. Record native checks and limitations precisely; physical-device/OS quotas and force-stop recovery are not inferred from unit tests.

Primary guidance: https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/long-running ; https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/manage-work ; https://developer.android.com/develop/background-work/services/fgs/timeout .
