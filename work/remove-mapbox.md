# Native MapLibre migration

The user accepted replacing Mapbox after the satellite/offline comparison. Work is on `codex/remove-mapbox`, pending integration; nothing pushed or deployed.

## Changes

- `ddc693e`: home map, track, latest location and marker overlays move to native MapLibre.
- `c99722b`: sighting route selector moves to MapLibre; Mapbox dependencies, Maven credentials, token resource and model conversion helper removed.
- Home uses MapTiler satellite with the configured ignored client key; without it, OpenFreeMap vector tiles render. Capture uses vector tiles. Existing bounded native satellite/vector offline databases are reused.
- Park fitting responds to window size and floating control measurements. Pan is disabled at the full-park minimum; zoomed camera centers are clamped to the park bounding box. Rotation and pitch remain disabled. Attribution is outside floating controls; latest-location clearance prevents markers covering the blue dot.
- `Waypoint.Point.asPoint()` is removed. Serialized lat/long fields, database schema, draft storage, repository and sync contracts are unchanged. Sample-route GeoJSON parsing now uses kotlinx serialization.

## Validation

`./gradlew :app:assembleDebug :features:safari:testDebugUnitTest` passed all 53 feature tests. The runtime dependency report contains zero `com.mapbox` artifacts. The signed ARM APK contains no Mapbox entries and supports arm64-v8a/armeabi-v7a. Certificate matches prior debug APKs. `MAPTILER_API_KEY= ./gradlew :app:assembleDebug` passed; its installed app rendered vector tiles correctly.

Actual API 37.1 native rendering was inspected at portrait 1080×2400, landscape 2400×1080 and compact 900×1100. Home actions, filters and attribution remain separate; the capture form scrolls to the timeline and Show earlier while Save stays reachable. Lion, time 11:20 and the expanded 60-minute route window survived configuration changes and a force-stop/relaunch; the draft then saved successfully in isolated demo storage. Existing app data was preserved throughout.

A full-park pan test produced identical map pixels before/after the gesture. Landscape park fitting was inspected after resizing. Cold airplane-mode launch rendered the main satellite map and vector capture route using previously downloaded packs. Emulator dimensions, portrait/light settings, connectivity and the original Before a drive demo scenario were restored.

Evidence is in `/private/tmp/safari-maplibre/`:

- `remove-mapbox-final-drive-portrait.png`, `remove-mapbox-home-landscape.png`, `remove-mapbox-home-compact.png`
- `remove-mapbox-capture-final-portrait.png`, `remove-mapbox-capture-landscape-scrolled.png`, `remove-mapbox-capture-compact.png`
- `remove-mapbox-recovered-draft.png`, `remove-mapbox-saved.png`
- `remove-mapbox-keyless.png`, `remove-mapbox-home-offline.png`, `remove-mapbox-capture-offline.png`
- `remove-mapbox-park-before-pan.png`, `remove-mapbox-park-after-pan.png`, `remove-mapbox-park-landscape.png`

Map filters, attribution, preview toolbar and animal picker Compose previews were also rendered and inspected in `features/safari/build/compose-previews/renders/`.

## Integration and limits

This branch includes the parent `codex/maplibre-prototype` commits and status-bar fix `6a4a2dc`; integrate its complete ancestry or review equivalent prerequisites. Historical evaluation notes and upstream Mapbox copyright notices are intentionally retained. Community sightings must avoid the removed SDK-only `asPoint()` helper; no durable data conversion is required.

Offline download controls remain in the secondary demo/map preview with bounded evaluation regions. This does not add arbitrary drive-region download UX or establish provider licensing for distribution. Satellite fonts remain limited to Latin/Greek/Cyrillic as evaluated. The separate MapTiler SDK basemap/offline trial remains available; it is not the main renderer. AAOS/Android Auto runtime and vehicle restrictions have not been validated. No new ADR number was allocated; accepted migration status is appended to ADR 0006.
