# Foreground transfers independent of scheduler backoff

ADR 0016 implements the user's requirement for WorkManager entry points and scheduler-independent foreground execution. This branch builds on the HTTPS correction and debug diagnostics in PR #7. The user subsequently confirmed that hosted sync succeeded on the phone after waiting for a retry.

CommunityTransfers contains credentials/catalogue/outbox/feed policy and HTTP execution without WorkManager APIs. RequiredOfflineMaps executes its native queue against an independent, versioned request journal. TransferExecution owns one shared process attempt per subsystem and joins foreground/background callers. Workers await that attempt and adapt outcomes, time bounds, progress and background foreground-service notifications. They do not detach work and immediately report completion.

ProcessLifecycleOwner starts transfers when activities enter the foreground. New outbox work, credential changes, explicit requests and connectivity wake the foreground loop directly. Eligible work is revisited every thirty seconds while foreground, respecting authentication pauses and Retry-After. Background workers retain their existing scheduling policies. Foreground success supersedes stale WorkManager retry history in the UI.

Map requests commit selection before scheduling, and commit Pause before cancelling either execution owner. Notification Pause now sends the same durable command. The existing native execution lease and interruption-safe pack creation/pause cleanup remain in use. Completion is conditional on journal generation. No database schema migration or compatibility backfill is added; old scheduler-only selections are not converted into the new journal. Existing prepared packs remain usable; unfinished older selections can be explicitly requested again.

Validation:

- Debug/release assembly and application debug lint pass.
- All 120 feature tests and 23 server tests pass with COMMUNITY_HTTP_TEST=1 and zero skips. New regressions cover foreground-only starts, manual retry bypass, one joined attempt, worker cancellation while foreground, background ownership across activity stop, cleanup before foreground takeover, durable pause/reopen, replacement generations and stale scheduler history after foreground success. Existing real HTTP exchange and current-schema partial-storage/retry tests remain intact.
- API 37 ARM emulator upgrade with existing credentials: foreground reconnect reaches the hosted HTTPS endpoint and reports successful community refresh. No test sighting was published.
- Native map-store fixture: intentionally restored eight completed packs and seeded a pending app-owned request without a map WorkManager entry. On offline process launch, all sections were skipped as already complete and the journal was completed. Start safari remained available; no provider redownload occurred. This fixture setup is not a claim of real interrupted network transfer acceptance.
- A second offline launch with an explicitly paused request retained all eight selected IDs and paused state, proving foreground startup did not consume paused intent.

Limitations: physical-device active transfer handoff, native partial transfer during actual connectivity loss, Android scheduling/foreground-service quotas and notification interaction under OEM restrictions remain acceptance work. Existing JVM/file-backed partial-transfer tests cover retry and cleanup contracts, not those platform guarantees. Build delivery uses the verified ARM-only APK and private Google Drive readback.
