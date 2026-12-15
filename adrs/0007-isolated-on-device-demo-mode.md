# 0007: Isolated on-device demo mode

- Date: 2026-12-15
- Status: Accepted
- Implementation: In-app scenario chooser and isolated demo state implemented in Android.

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
