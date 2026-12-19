# Visible community sync status

Implemented through `02c5e8f`, with durable-state observation checkpoint `12d99fd`.

The home header has a compact community action beside Offline maps. Icons distinguish offline, waiting, actual worker activity, completed sync, retry delay and access attention. A quiet badge counts every public sighting in the durable outbox (not only the worker's 100-record page); visual counts cap at 99+ while accessible text/details retain the full count. Isolated practice does not display the real community status.

Tapping shows queued uploads and the last persisted community refresh. Sync now is available when connected, authorized and not already running or server-delayed. Review connection opens the existing debug access screen when credentials need attention. Observing status does not schedule work. Workers, retry policy, publishing eligibility and the current database schema remain the existing ones; only a count query and reactive reads were added. Normal periodic waiting is not shown as active sync, while an explicitly queued immediate refresh prevents a misleading Synced state.

Verification:

- 110 feature tests pass with HTTP enabled, zero failures/errors/skips; debug/release builds and app lint pass. Final log `/private/tmp/safari-sync-status-final-checks.log`. The initial lint run was cancelled after its Kotlin PSI walker stalled during ongoing edits; the finished source passed in a fresh run.
- New state tests cover pending and never-refreshed feeds, offline state retaining counts, real worker activity versus queued/retrying work, unavailable/missing/paused access, and typed server retry deadlines. A file-backed test queues 105 public observations plus a personal rhino, verifies 105 pending despite the 100-record upload page, uploads one page, reopens storage with 5 pending and the same refresh timestamp, then completes it.
- Actual Compose renders inspected for 360dp normal headers across states, 640dp compact layout at 130% font scale, 320dp layout at 200%, and offline details. Fixed a clipped count by placing the badge beside the icon in a growing touch target; the title stays one line. Details scroll on short windows. The animated spinner preview reports an expected unsettled capture and its latest frame was inspected.
- An ARM API 37 emulator retained existing app data on install. Airplane mode showed the real Offline action and last persisted refresh, with Sync now disabled in native semantics. Saving a Lion offline changed the live badge to 1. Finishing the test drive, force-stopping, reopening and installing the final APK retained that pending count without clearing storage. This native check does not claim all online/server-error states or hosted exchange were exercised again.

Preview copies: `build/outputs/sync-status-{headers,large-text,compact,details}.png`. Native evidence: `/private/tmp/safari-native-acceptance/sync-status-{offline,pending}.png`. The test drive was finished, the app stopped, network defaults restored and the task-owned emulator shut down. No hosted publication was performed.

ARM-only APK delivery uses the private Google Drive workflow, with signature/ZIP/ABI verification and checksum readback. No push or deployment is included.
