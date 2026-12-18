# 0012: Default development drive simulation

- Date: 2026-12-18
- Status: Accepted
- Implementation: Requested and dispatched to the active map/offline-preparation workstream; implementation and verification pending.

## Context

Development currently requires choosing among several demo scenarios. The live-GPS scenario also depends on the physical device's location and movement. Testing the normal start, drive, capture and finish flow should be deterministic from anywhere.

## Decision

In development/debug builds, remove the normal UI for selecting, changing or exiting demo scenarios. When no simulated safari is active, provide Skukuza base camp as the current location. Retain the full-park overview framing when no drive is active; the fixed location does not imply zooming the home map into camp.

Starting a safari must actually start a foreground service and replay a drive from `features/safari/src/main/assets/waypoints.geojson`, independently of real device GPS. The service supplies advancing positions to the active route and capture flow, including while the UI is backgrounded. Do not request location access solely to replay local data. Configure the debug foreground service for its actual work, with an appropriate notification and platform declarations.

Persist the session and replay progress so process/service recreation resumes the same drive without resetting its clock or duplicating fixes. Use typed timestamps and durations. Keep the sample route's established timing as the baseline; document any intentional playback-speed transformation. Finishing stops the playback and returns the idle location to Skukuza. Never start concurrent replay loops for repeated start commands.

The default development flow exercises the mandatory preparation requirement in ADR 0011 before a new drive starts. It must not inherit the old demo controls' readiness bypass. Active recording and saving still survive loss of map content.

Keep the automatic simulation specific to debug builds. Release location recording remains based on actual GPS. Retain existing simulated-data isolation from real journals and community publishing; simplifying entry controls is not authorization to publish invented locations. Preserve existing real data and drafts when introducing the flow. Internal scenario/test helpers can remain without appearing in the normal development UI.

## Consequences

This supersedes the development entry/scenario-selection UX and live-GPS default assumptions from ADR 0007. Its isolation and durable-recovery requirements remain applicable. Release onboarding and a possible user-facing practice experience remain separate product work.

Verify idle Skukuza behavior with GPS elsewhere or unavailable, required preparation, actual foreground-service launch, advancing background replay, finish behavior, restart recovery, absence of duplicate fixes, and debug/release separation. Simulated observations must not enter outgoing community work.

## Open questions

- What replay speed best supports development, and how should any speed transformation affect observation timestamps?
- How should existing saved demo scenarios be resumed or retained when the chooser is removed, without deleting their data?
