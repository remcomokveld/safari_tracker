# 0007: Isolated on-device demo mode

- Date: 2026-12-15
- Status: Accepted; development entry/scenario UX superseded by [ADR 0012](0012-default-development-drive-simulation.md)
- Implementation: In-app scenario chooser and isolated demo state implemented in Android.

ADR 0012 requests a default debug simulation with no scenario chooser and a foreground-service route replay using the normal database and sync pipeline. That replacement is pending implementation; this record retains the earlier scenario decisions and verification history. Isolation applies to explicit legacy scenario/test fixtures; the default development flow uses ordinary durable recording and recovery.

## Context

We need to preview different app states on a phone, including outside a national park and without a live recorded journey. The previous fake-location controls wrote sample drives into the real database.

## Decision

Provide a visible Demo entry on the home map and named scenarios for before a drive, a new drive, the recorded Kruger drive, a GPS recording gap, and a finished drive.

Run the regular recording and map screens against a separate in-memory implementation of the safari state. It has no database, location-service, or network dependency. Starting, recording sightings, and finishing a demo drive affect only that state. Real saved sightings and any ongoing real drive remain separate.

Show a demo banner with change-scenario and exit actions. Changing or leaving a scenario returns to the map and discards the previous screen's draft state. Selecting a scenario again resets its sample data.

Use `features/safari/src/main/assets/waypoints.geojson` as the route source. Its sample timestamps are uniformly rescaled to a five-hour drive, preserving every recorded GPS coordinate and the relative spacing between samples. The demo preserves those adjusted intervals and shifts timestamps so the route ends at the current demo time. The recording-gap scenario omits an interior interval; it must not invent replacement GPS positions. Seed example sightings on recorded fixes and keep them recent enough for the default map filter. Stop markers are derived from the sample positions and adjusted timestamps; do not invent pauses to populate the UI.

## Consequences

The demo can be opened without location permission. Shared screens and UI behaviours are exercised rather than maintained as separate mock screens. Demo observations must never reach production storage or eventual upload queues.

Originally, temporary demo edits could reset to the scenario baseline after recreation. This part is superseded by [ADR 0008](0008-durable-drive-and-draft-recovery.md), which persists and restores the active demo and its edits. Demo records remain isolated from the real journal. Basemap availability still depends on Mapbox and cached map resources; this does not implement downloadable offline maps.

## Open questions

Whether to retain the demo entry for the Play Store release, and which future scenarios should cover community confirmations, photo uploads, and server errors, remain undecided.

## Implementation notes — live GPS in Kruger

The user requested an additional live GPS scenario. “Live GPS in Kruger” requires the normal location permission and anchors its first valid fix near Skukuza (-25.005378, 31.60012). Later fixes use the same latitude/longitude translation, including longitude wrapping; their real timestamps are retained. It starts without an active drive. Start safari begins recording shifted fixes in demo storage, and Finish safari ends that demo drive. This is a fixed offset, not route snapping or a boundary clamp; sufficiently large movement can leave Kruger. Selecting the scenario again chooses a fresh origin.

The UI and foreground location service now share one application-scoped demo controller. Only this scenario consumes live GPS; sample scenarios keep their asset-only behavior and permission-free controls. Raw fixes continue through the existing real-drive path unchanged; shifted fixes never enter the real journal. An optional `gpsOrigin` field in the existing isolated demo snapshot persists the translation alongside the latest shifted fix and active demo route. Older snapshots remain readable. No SQL, repository protocol, or synchronization contract changes are required.

Demo GPS recording uses the existing foreground service and notification, continues while an active demo drive is in the background, and participates in sticky-service recovery. On app reopening after force-stop, recording resumes with the saved origin; the missing interval remains missing. GPS availability and Android foreground-service restrictions still apply. See `work/live-gps-demo.md` for verification and integration notes.
