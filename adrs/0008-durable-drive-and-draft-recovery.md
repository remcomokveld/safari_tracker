# 0008: Durable drive and draft recovery

- Date: 2026-12-15
- Status: Accepted
- Implementation: SQLite drive recovery, persistent drafts/demo snapshots, save deduplication, and service restart handling implemented; recovery checks required when changing these paths.

## Context

Android can recreate an activity or kill an app process during a long drive. Preserving only Compose memory or an Android saved-state bundle is insufficient. A user must not lose the active journey, saved observations, or an unfinished sighting.

## Decision

Keep drive sessions, waypoints, and saved sightings in SQLite. Persist an unfinished sighting's animal, absolute observation time, and timeline range in DataStore, keyed by drive and real/demo context. Recover an interrupted open draft on a fresh launch even when no saved-state bundle is available. Explicitly closing the form keeps its input for later use without forcing it open on the next launch.

Serialize persistent UI edits in order using application-scoped work. Clear a draft only after its observation has been stored. Give draft submissions a persistent operation ID and enforce uniqueness in SQLite, so retrying after interruption cannot insert a duplicate. During recovery, discard drafts whose operation is already saved.

Persist demo mode, its original sample timestamps, its active/finished session, and added sightings separately from real drive data. Restoring a demo must not regenerate its baseline or shift its clock again.

Handle currently known configuration changes in place with `android:configChanges="allKnown"`. Continue to support process recreation; the manifest setting is not a persistence mechanism. Android resource updates must still propagate through the framework and Compose. See [Android configuration handling](https://developer.android.com/guide/topics/resources/runtime-changes) and [ActivityInfo](https://developer.android.com/reference/android/content/pm/ActivityInfo).

When Android restarts the sticky location service, check the durable active-session record and restart GPS recording if a drive is still active and permission is available. The notification opens the app's activity. An interval without recorded GPS remains a gap rather than an invented route.

## Consequences

Do not write the same GPS fix repeatedly. Replay advances by timestamp, and duplicate writes are ignored. Read existing identical fixes once without deleting stored history.

Persisted state and migrations must be tested by reopening their storage and replaying interrupted saves. Configuration handling does not prevent process termination or Android's restrictions on restarting services. A force-stopped app resumes recovery when the user opens it again.

This refines [ADR 0007](0007-isolated-on-device-demo-mode.md): temporary demo edits now survive recreation and process death after persistence, rather than intentionally resetting to the baseline.

## Open questions

ADR 0009 implements durable metadata outgoing work, background retries and idempotent server acknowledgements. Future photo-transfer and confirmation queues must meet the same durability and retry requirements; their protocols remain planned work.

## Verification notes — 2026-12-16

The adaptive map/logging milestone retains the existing persistence implementation. Native demo checks recovered a selected Lion, an edited 20:53 absolute observation time, and the expanded 20:18–21:18 range after a force-stop and fresh launch. Saving that recovered draft and launching again produced four demo sightings and one applied operation. The feature unit suite also passed its storage reopening, interrupted-save, and retry checks. See `work/map-logging-ux.md` for coverage and integration notes.
