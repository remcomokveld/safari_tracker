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
