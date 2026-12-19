# 0012: Default development drive simulation

- Date: 2026-12-18
- Status: Accepted
- Implementation: Integrated into main: idle Skukuza location, foreground route playback, normal preparation/journal/draft/sync paths and persistent replay recovery. Automated storage/recovery tests pass; physical-device drive/background acceptance remains follow-up.

## Context

Development currently requires choosing among several demo scenarios. The live-GPS scenario also depends on the physical device's location and movement. Testing the normal start, drive, capture and finish flow should be deterministic from anywhere.

## Decision

In development/debug builds, remove the normal UI for selecting, changing or exiting demo scenarios. When no simulated safari is active, provide Skukuza base camp as the current location. Retain the full-park overview framing when no drive is active; the fixed location does not imply zooming the home map into camp.

Starting a safari must actually start a foreground service and replay a drive from `features/safari/src/main/assets/waypoints.geojson`, independently of real device GPS. The service supplies advancing positions to the active route and capture flow, including while the UI is backgrounded. Do not request location access solely to replay local data. Configure the debug foreground service for its actual work, with an appropriate notification and platform declarations.

Persist the session and replay progress so process/service recreation resumes the same drive without resetting its clock or duplicating fixes. Use typed timestamps and durations. Keep the sample route's established timing as the baseline; document any intentional playback-speed transformation. Finishing stops the playback and returns the idle location to Skukuza. Never start concurrent replay loops for repeated start commands.

The default development flow exercises the mandatory preparation requirement in ADR 0011 before a new drive starts. It must not inherit the old demo controls' readiness bypass. Active recording and saving still survive loss of map content.

Keep the automatic simulation specific to debug builds. Release location recording remains based on actual GPS. Feed simulated fixes into the normal safari state, repositories and existing SQLite database. Use the same database name, schema, migrations, drive/sighting persistence and species-based outgoing sync rules as the ordinary application flow. Do not introduce a separate debug database, journal namespace or authoritative demo snapshot. Preserve existing data, active drives and drafts when introducing the source replacement. Internal isolated scenario/test helpers can remain without appearing in the normal development UI or owning the default development drive.

The user explicitly clarified that debug builds must not use a different database. This corrects the initial implementation brief's assumption that the default simulator should retain legacy demo-store isolation: only the location source changes for development; normal storage and sync continue to be exercised.

## Consequences

This supersedes the development entry/scenario-selection UX, live-GPS default assumptions and separate demo persistence from ADR 0007 for the default development flow. Durable recovery remains required. Explicit isolated test fixtures and any future user-facing practice experience remain separate from that flow. Release onboarding remains separate product work.

Verify idle Skukuza behavior with GPS elsewhere or unavailable, required preparation, actual foreground-service launch, advancing background replay, finish behavior, normal database reopen/recovery, absence of duplicate fixes, and debug/release location-source separation. Sightings recorded during development playback must use the normal persistence and public-species policy, including outgoing work for eligible species and no outgoing work for personal species.

## Open questions

- What replay speed best supports development, and how should any speed transformation affect observation timestamps?
- How should existing saved demo scenarios be resumed or retained when the chooser is removed, without deleting their data?
