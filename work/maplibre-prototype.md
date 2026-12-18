# MapLibre comparison prototype

Branch: `codex/maplibre-prototype`. Open Demo → Compare MapLibre and Mapbox. Switch between the same whole-park/sample-drive views. Normal home and logging continue using Mapbox. The preview creates isolated sample state with no persistence callback or journal access.

## Implementation

- MapLibre Compose 0.22.0 alongside Mapbox; no SDK replacement yet.
- OpenFreeMap vector tiles based on OpenStreetMap/OpenMapTiles; bundled Liberty vector subset, with raster background removed and one font stack. Attribution links and upstream license notices are included.
- Existing full route/gaps, latest-location dot, animal markers/details and inverse Kruger scrim. Overlapping preview markers are suppressed; zooming reveals more. No clustering decision is made.
- Size-dependent minimum zoom, locked park center at minimum, center bounded to park after zoom; native viewport-bounds constraints deliberately avoided because those zoom the entire viewport into the box. Resizing submits the fit after the new minimum is applied.
- Separate durable `filesDir/map-preview/maps.db`; stable pack metadata, interrupted downloads resume without duplicates. No journal, sync, database migration, repository or server changes.
- Park overview: maximum zoom 11, conservative 258-tile bound. Sample-drive detail: maximum zoom 14, 297-tile bound. SDK resource counts include fonts/sprites, not just tiles. Downloads pause at 40 MiB or 2,800 tiles; OpenFreeMap permits 50 MB/3,000 tiles per pack. Unique app User-Agent and default native download concurrency.
- Downloaded-only switch clears only the prototype ambient cache and forces this MapLibre runtime offline. Pack definitions/content remain. It does not change Mapbox connectivity.

## Validation

- Debug assembly and all 44 safari feature unit tests passed. Four new tests cover invalid download ranges, tile budget, all-corner viewport fits and reduced landscape minimum.
- Actual emulator native rendering: portrait 1080×2400, landscape 2400×1080 and compact 840×1050 at density 420; Compose toolbar preview at 320 dp also rendered. Animal cards no longer overlap at short sizes. Whole-park portrait map pixels remained identical after a pan gesture at minimum zoom; full park refitted in landscape. Mapbox and MapLibre sample-drive renders inspected.
- Downloaded overview reached Ready at 24,579 KB and detail at 23,325 KB. Interrupted detail download by force-stop; reopened at 200/559 resources, 17,183 KB, Paused; Resume completed it. Overview remained Ready.
- Enabled downloaded-only mode, turned airplane mode on and Wi-Fi/mobile data off, force-stopped/reopened app. Park, sample drive and zoomed detail rendered with labels and icons; both packs still Ready.
- App installed with `adb install -r`; no app data cleared. Emulator size, rotation and connectivity restored.

Evidence is in `/private/tmp/safari-maplibre/`: `final-park-portrait.png`, `park-after-pan.png`, `final-park-landscape.png`, `final-drive-landscape.png`, `final-drive-compact.png`, `mapbox-drive.png`, `cold-offline-park.png`, `cold-offline-drive.png`, `cold-offline-detail.png`, `download-recovery.xml`, `packs-ready.xml`, `cold-offline-packs.xml`, `final-build.log`, `preview.log`. These temporary artifacts are local, not committed.

## Integration and remaining decisions

Commits: `8448599` regions/dependency/tests; `7682527` comparison/offline packs/assets; `41153ea` resize and marker fixes. Parent `6a4a2dc` contains the requested system-bar contrast fix and must be included if integrating onto main. No push or main integration performed for this prototype.

MapLibre Compose is beta. This prototype uses a light vector style and keeps both engines, increasing APK size; it is not a complete migration or automotive implementation. Camp/road/river labels were observed, but gates/waterholes and park-wide POI completeness still need a coverage audit. Full-park high-detail offline downloads are outside these bounded packs. A replacement decision must coordinate style/coverage, offline UX and production tile hosting/provider terms, SDK stability, and parked/in-motion automotive requirements. No new ADR number is consumed.

Provider offline policy: https://openfreemap.org/ . MapLibre APIs: https://maplibre.org/maplibre-compose/ . Upstream style/license references and exact modifications are recorded in `features/safari/src/main/assets/map-preview/NOTICE.txt`.

## MapTiler satellite trial setup

Add `MAPTILER_API_KEY=your_key` to the root ignored `local.properties`, or set the `MAPTILER_API_KEY` environment variable when building. No key is required for existing vector/Mapbox views. The key is compiled into the APK, as expected for a mobile client key; use a development key with suitable restrictions/quotas. Do not commit it.

The preview toolbar adds Satellite (online), using MapTiler Hybrid v4, existing route/icons/scrim and camera constraints. Selecting it returns MapLibre connectivity to Automatic. It owns a separate temporary 10 MiB cache and exposes no offline download action. Existing OpenFreeMap packs retain their original style and storage. Footer includes linked official MapTiler logo and text attribution; the logo paths are converted directly from https://api.maptiler.com/resources/logo.svg .

Without configuration the preview shows setup guidance. A failed base-style load shows a generic connection/key-access error and Retry; raw URLs and provider error text are not displayed. MapTiler satellite offline packs remain out of scope pending licensing.

Validation: keyed debug assembly and all 44 feature tests passed; updated 320 dp toolbar preview rendered and inspected. Actual native satellite rendering verified at 1080×2400 portrait, 2400×1080 landscape and 840×1050 compact sizes. Park, full sample track/gaps, latest location, animal icons, scrim and attribution rendered. Key copied from main checkout into ignored worktree configuration without displaying it. Existing vector packs remain Ready. Emulator display settings restored; no app data cleared. Evidence: `/private/tmp/safari-maplibre/satellite-{park,drive,landscape,compact}-native.png`, `satellite-key-build.log`, `satellite-vector-packs.xml`.

## MapTiler Offline Pack API trial

Open Demo → Compare MapLibre and Mapbox → Satellite (online) → Offline trial. Download the bounded Skukuza sample-drive region, then View pack. This dedicated viewer uses MapTiler SDK 2.7.0 (`com.maptiler:maptiler-sdk-kotlin`) for both pack management and rendering; no private pack-file parsing or MapLibre bridge is used. The rest of the comparison and normal home remain unchanged. This viewer evaluates the basemap only; sample track/animal overlays have not been ported to the MapTiler SDK.

- SDK packs live under its own `filesDir/MapTilerSDK/Offline`, outside all safari/demo journals and the earlier vector-pack DB. Stable app metadata reopens and reuses our pack after process restart. Downloads use a process-owned coroutine; incomplete persisted packs can be resumed manually after restart. This is not a background WorkManager download implementation.
- Hybrid v4, pixel ratio 1, zoom 0–13, maximum 1,000 resources. SDK planning rejected zoom 14 at 1,106 resources before downloading. The SDK parameter is named maxTileCount but its planner budget also counts glyph/sprite resources. No budget increase was needed.
- UI supports pause/resume, removal, expiry and refresh of expired packs. SDK defaults to 30-day expiry. Provider errors show status/limits without raw resource URLs, which can contain the client key. Two new tests cover actionable statuses and credential redaction.
- The SDK renderer wraps a web map in a WebView. Its pack server binds loopback; its merged network security config permits local HTTP only for localhost/127.0.0.1. The supported loadOfflinePack call is queued before map-ready, which is necessary for cold offline starts.
- Explicit linked official MapTiler logo and copyright strip added after native testing showed the built-in offline attribution was missing. No scale bar. Telemetry disabled for this trial.

Validation: debug assembly and all 46 feature tests passed. Actual SDK download reached 596 resources, reported 26,432 KB; on-device offline directory used 35,300 KB including metadata/filesystem overhead. Paused at 410/596, force-stopped/reopened the app, observed persisted Paused 410/596, then resumed to Ready. Cold process starts rendered satellite imagery with airplane mode on, Wi-Fi off and mobile data off. Final attribution/map UI inspected at 1080×2400 portrait, 2400×1080 landscape and 840×1050 compact; updated 320 dp status/attribution Compose preview rendered and inspected. Emulator display/connectivity settings restored; never cleared app data.

Evidence: `/private/tmp/safari-maplibre/pack-recovered.xml`, `pack-ready.xml`, `pack-final-airplane-{portrait,landscape,compact}.png`, `pack-final-build.log`, `pack-final-preview.log`. The trial demonstrates technical offline rendering; it does not establish production download licensing or validate automotive support. Replacing the main renderer still needs an agreed architecture decision and parity work for tracks, icons, interactions, recovery and car targets. No new ADR number reserved or consumed.

## MapLibre satellite offline trial

Open Demo → Compare MapLibre and Mapbox → Satellite → Offline maps → Download → View drive. The same MapLibre renderer now uses MapTiler satellite resources from its own durable offline store, with the existing full track/gaps, latest location, animal markers/details, inverse park scrim, fitting and camera constraints. The prior MapTiler SDK basemap trial remains accessible through Compare MapTiler SDK pack trial. Normal home still uses Mapbox.

- Dedicated `filesDir/map-preview/satellite.db`; only the old temporary online satellite cache is abandoned, not migrated or deleted. Stable pack metadata reopens/reuses the sample-drive region; no journal, repository, sync, migration or server changes.
- Unmodified remote Hybrid v4 style URL, camera zoom 0–13, device pixel ratio; map and pack use the exact same URL/runtime. Limit watcher pauses at 64 MiB or 1,000 tiles. Resume/remove controls handle persisted incomplete packs. No MapTiler SDK server or internal pack-file parsing is involved.
- Full font downloads reached the 64 MiB guard before completion. A supported MapResourceProvider now supplies empty glyph sets only for MapTiler font ranges outside Latin/Greek/Cyrillic coverage, using the same Unicode ranges as the MapTiler SDK's default offline subset. This restriction applies to both online/offline use of this prototype satellite runtime. Font weights, permitted glyphs, style, imagery and vector tiles remain provider resources. Unsupported scripts intentionally do not render. Non-font requests, unknown URL formats and other providers are never intercepted. Two tests cover accented Kruger names, punctuation, Greek/Cyrillic, non-Latin omission and request isolation.
- Downloaded-only control clears only the satellite ambient cache before disabling MapLibre network requests. Durable satellite packs, earlier vector packs and MapTiler SDK packs are kept.

Validation: debug assembly and all 48 feature tests passed. Force-stopped the initial active download at 128/2,003 resources (9,108 KB); reopening storage restored it as Paused and Resume advanced it. After the font-coverage adjustment, the completed pack reported 10,778 KB. Cleared satellite ambient cache and verified Ready with downloaded-only enabled. Cold process startup with airplane mode ON, Wi-Fi OFF and mobile data OFF rendered imagery, zoomed detail, full track, gaps, latest position and animal markers. Portrait 1080×2400, landscape 2400×1080 and compact 840×1050 captures inspected; 320 dp status preview rendered and inspected. The smaller pack size is not a byte-for-byte resolution comparison with the SDK trial because the APIs differ in camera/tile zoom and pixel-ratio handling.

Evidence: `/private/tmp/safari-maplibre/native-satellite-recovered2.xml`, `native-satellite-budget.xml`, `native-satellite-subset-progress.xml`, `native-satellite-offline-only.xml`, `native-satellite-final-ready.xml`, `native-satellite-cold-{airplane,detail,landscape,compact}.png`, `native-satellite-subset-build.log`, `native-satellite-preview.log`. Emulator display/connectivity restored; never cleared app data.

Commits: `258c6d7` durable MapLibre satellite download UI/storage; following checkpoint adds bounded glyph coverage and verification. Renderer migration and production offline licensing remain separate decisions; this trial does not consume an ADR number or validate automotive support.
