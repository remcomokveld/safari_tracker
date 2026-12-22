# 0010: Versioned park catalogue with offline caching

- Date: 2026-12-18
- Status: Accepted
- Implementation: Shared baseline, Ktor endpoint, durable Android cache and presentation bindings implemented. Production hosting and authentication remain outside the local development milestone.

## Context

Park names, boundary geometry, species metadata and featured ordering were separately hardcoded in the app. The start-drive eligibility check used a much broader rectangle than the map's actual park boundary. Correcting reference data should not require a new app release or make recording depend on connectivity.

## Decision

Keep one canonical baseline at `community/src/commonMain/composeResources/files/park-catalogue.json`. Android and the Ktor server load the same resource. A snapshot contains a schema version, monotonically increasing revision, ISO `publishedAt`, stable park ID, display name, map centre, GeoJSON boundary, species metadata, featured species IDs and public-species IDs. Animal's serialized shape and stable IDs remain unchanged. Timestamps use `kotlin.time.Instant` in Kotlin and ISO text on disk and over HTTP.

Serve `GET /v1/parks/ZAF-KNP/catalogue?afterRevision=N`. Return the complete snapshot for a different revision, or 204 with no body when unchanged. The local server optionally accepts a catalogue JSON path at startup; edit that source, increment its revision and restart to publish a new snapshot. A revision is immutable. The server validates a configured snapshot against the bundled baseline before starting. This is a public reference-data endpoint, not a remote command/configuration system.

Android starts with the bundled baseline and loads the last valid durable snapshot from a dedicated DataStore. Store whole validated snapshots atomically before exposing them to readers. Reject unsupported schemas, malformed/bounded geometry, duplicate or removed species IDs, unknown featured IDs and changes to the agreed publishing list. New revisions must retain every ID from the previous cached catalogue so saved sightings and drafts keep their references. Reject a different payload for an existing revision and ignore older server revisions. A failed refresh retains the last good snapshot. This adds no SQL migration and never clears drive, sighting or draft data.

The existing quiet WorkManager job refreshes the catalogue independently of metadata uploads. A catalogue failure does not prevent sighting sync; the worker retries later. Recording and rendering use local data only. Catalogue loading has a durable-read barrier when resolving stored species IDs. Active sighting flows also observe catalogue updates, allowing newly introduced personal species to be recorded without restarting the app.

Use the same cached boundary for map rendering and point-in-polygon eligibility, including polygon holes. Park title, map centre and featured picker order come from the same snapshot. Demo presentation uses the reproducible bundled snapshot and retains its separate sighting/draft stores. Layout, icons, GPS sampling, route interpretation and recovery behavior remain app-owned.

## Publishing safety

The catalogue describes the public list but cannot expand it: both its validation and the sighting server retain the explicit seven-species allowlist from ADR 0002. Rhino remains excluded. Newly added species are personal by default. Changing the publishing policy requires a separate product/protocol decision; it is not enabled by editing this JSON file.

## Limits and follow-up

This milestone supports Kruger and Polygon GeoJSON features, with holes; additional parks, geometry types and localization need explicit evolution. The catalogue does not change map-provider credentials, the bootstrap server address or client execution limits. There is no expiry that blocks offline recording. Server rollback does not downgrade an accepted client revision. Production transport trust, catalogue administration, retention of historical reference data and distribution remain deployment work. The existing release endpoint remains empty, so production sync is disabled.

The Compose title and picker can be rendered in isolation; native Mapbox behavior and device background scheduling need device validation. Tests cover geometry eligibility, immutable revisions, policy enforcement, durable cache reopen, invalid/offline updates, new-species sighting recovery and real Ktor HTTP conditional downloads.

## Validation checkpoint

All 50 Android feature tests and nine Ktor server tests pass with real socket integration enabled. Debug and release APK builds pass; the shared baseline resource is present in the APK. The original animal and boundary data compare equal to their new bundled representation. Park title and animal-picker Compose previews were rendered and inspected. No application data was cleared, and no migration was added. Native Mapbox/device behavior remains unverified in this milestone.
