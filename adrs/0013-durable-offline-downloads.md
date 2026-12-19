# 0013: Durable user-requested offline map downloads

- Date: 2026-12-18
- Status: Superseded by [ADR 0016](0016-foreground-transfer-execution.md) for request intent and execution ownership; bounded packs and background scheduling remain in force.
- Implementation: Integrated into main with expedited scheduling through `2c04969` in the consolidated two-person beta. Debug/release builds, app lint and the HTTP-enabled feature/server suites pass. Physical-device background/quota acceptance remains follow-up.

## Context

The user approved moving Download all and individual required-map downloads into WorkManager so an explicit request can continue after backgrounding or process death. The previous app-owned coroutine queue retains packs but loses the requested continuation when the process exits.

## Decision

Persist the explicit selection of bounded required sections in one unique WorkManager request for the current versioned map plan. Keep existing unfinished work rather than creating parallel queues. Do not enqueue map work on ordinary startup or periodically absent a prior user request. A cold worker opens the application-owned native map store independently of activity/Compose, skips complete usable packs and resumes partial native pack identities sequentially. The native map database remains authoritative for content/readiness; the normal drive/draft database, application ID and sync policy are unchanged.

Use connected-network constraints and exponential retry for interrupted connectivity/platform scheduling. Bound each attempt to eight minutes and retain native progress before yielding/retry. Promote actual download execution with WorkManager foreground dataSync execution and a quiet progress notification with explicit Pause all. On Android 12 and newer, complete-only checks need no foreground notification; older platforms may require one to start expedited work. Provider region/tile/byte limits, native default concurrency and the identifying User-Agent remain unchanged.

Pause all durably cancels the unique requested work and never deletes packs. Once cancellation is acknowledged, WorkManager must not automatically retry it; only a new explicit Resume action creates a new request. Keep cancellation cleanup and a new worker behind a single repository execution lease, so a cancelled worker finishing native creation/pause cannot overlap a new SDK download owner. Individual controls, removals and runtime reopen respect durable work and the execution lease.

WorkManager persists scheduling, not an uninterruptible execution promise. Android 16 foreground workers consume JobScheduler quota, and Android 15 dataSync foreground execution has a shared six-hour background budget. Constraints, quotas, reboot/force-stop policies and user system Stop can delay/stop execution. Existing prepared maps still permit offline start independently of this scheduler, and active drive/capture saving never depends on download execution.

## Consequences and validation

Explicit download and resume requests use expedited WorkManager scheduling with `RUN_AS_NON_EXPEDITED_WORK_REQUEST`: exhausted expedited quota falls back to regular work rather than dropping the request. The worker supplies its initial foreground notification before execution for Android versions before 12, then updates it with actual section progress. Connectivity constraints, unique work, pause and retry behavior continue to apply; expedited scheduling does not promise immediate or uninterrupted execution.

The expedited follow-up passes debug/release builds, app lint and 103 feature tests (one opt-in test skipped). Database-reopen assertions verify persisted expedited status and fallback policy for initial and resumed requests; an Android 11 worker test verifies the foreground callback before native execution. Existing queued regular requests are retained by unique-work KEEP; the next explicit request after completion or Pause/Resume uses expedited scheduling.

This supersedes the process-owned continuation choice in ADR 0011's Download all implementation notes. User-requested pending work may resume automatically after process death; acknowledged Pause all remains cancelled. No new arbitrary areas, ambient prefetch, native download concurrency changes, database migration, provider permission claim or destructive repair is introduced.

Validate unique scheduling, durable selection/cancellation, cold worker startup, native single-owner cancellation cleanup, saved-pack skipping/partial identity, interrupted/retried progress, constraints/connectivity, failure classification, foreground manifest/notification and app-independent offline readiness. Record native checks and limitations precisely; physical-device/OS quotas and force-stop recovery are not inferred from unit tests.

Primary guidance: https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/long-running ; https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/manage-work ; https://developer.android.com/develop/background-work/services/fgs/timeout .

## Implementation evidence

`24d38fd` implements unique WorkManager scheduling and app-independent native-store startup. `7d56426` adds the cancellation execution lease, cold empty-store preparation guard and recovery tests. The selected version/section IDs live in WorkManager input data; actual native packs remain authoritative. Cancellation during native creation retains exclusive ownership through pause cleanup. Removal/reopen checks consult durable pending work under the command/mutation locks, independently of UI emission timing.

Debug/release assembly and lint pass. The feature suite has 103 tests: 102 passed, one opt-in HTTP test skipped. Framework tests reopen the actual on-disk WorkManager database to verify unique selection and acknowledged cancellation. Worker tests reopen file-backed pack fixtures across interruption/retry and cover completed skipping, foreground promotion, permanent/transient failures, bounded attempts and cancellation cleanup.

An ARM emulator offline cold launch retained all eight completed sections with no automatic request; native region IDs, definitions and descriptions matched the prior snapshot. The short-screen Compose preview was rendered and inspected. No provider redownload, journal reset or native cache clearing was performed. End-to-end native background transfer/process kill/reconnect and physical-device quota/notification behavior were not exercised for this milestone. See `../work/durable-offline-downloads.md` for evidence and limits.
