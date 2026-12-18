# Live GPS in Kruger demo

Branch: `codex/live-gps-demo`, based on the complete MapLibre migration branch through `076c1b9`. Implementation checkpoint: `872d488`.

Open Demo → Live GPS in Kruger, grant location access if requested, wait for a fix, then Start safari. The first valid GPS coordinate is offset to a fixed point near Skukuza. Subsequent fixes retain the same offset and real timestamps. The translation is in latitude/longitude degrees, so local east-west distances depend on source latitude; this is a positioning demo, not a geodesic replay. It neither snaps to roads nor reanchors to stay inside the park. Reselecting the scenario resets the anchor and demo edits. Finish safari, change scenario and Exit demo retain their existing meanings.

Only the isolated demo snapshot gains an optional `gpsOrigin` field. The real journal, SQL, sightings schema and sync contract are unchanged. The application-scoped controller shares the durable demo between Compose and the existing foreground location service. The service continues feeding unmodified fixes to any real drive. Live demo fixes are translated only inside DemoSafariState; all other demo scenarios ignore them. Background retention and sticky restart recognize active live demo drives. No missed GPS fixes are invented.

## Checks

- `./gradlew :app:assembleDebug :features:safari:testDebugUnitTest` passed; after adding targeted tests the feature suite passed all 56 tests.
- New tests cover initial anchoring, fixed movement deltas, timestamp preservation, duplicate/stale/invalid fixes, finish behavior, sample-scenario isolation, reselecting/reanchoring, reopening actual DataStore storage, stable origin/route continuation and exit without resurrection.
- Native API 37.1 emulator: chooser and label inspected, Start safari enabled after a real location-provider fix; injected emulator movements produced three demo route fixes, including a fix while the activity was backgrounded. A force-stop/relaunch preserved the exact recorded prefix and origin, then accepted another fix. The rendered route and latest-location dot appeared near Skukuza.
- Rendered and inspected `LiveGpsDemoBannerPreview` using Compose preview CLI. Native evidence: `/private/tmp/safari-maplibre/live-gps-chooser.png` and `live-gps-recovered.png`; test logs: `live-gps-tests.log`.
- Installed with `adb install -r`, without clearing app data. Restored the original emulator GPS coordinate and Before a drive demo scenario after testing. No emulator display/connectivity settings changed for this milestone.

## Integration

Review the full MapLibre ancestry before integrating; nothing pushed, deployed or merged. The shared interface addition is `SafariGraph.demoController`, and the existing demo snapshot adds a defaulted optional field. Community synchronization should continue reading only the real journal. ADR 0007 records the accepted scenario; no new ADR number used. Automotive runtime validation remains separate.

## PR #3 conflict-resolution checkpoint

Merged main through `ac460dc` into the feature branch for review. Preserved main's community sync, tester-access wiring, catalogue storage, dynamic park title and species ordering, alongside MapLibre and the live GPS demo. Main's cached/bundled catalogue now supplies MapLibre's scrim, overview fit and camera bounds; the deleted legacy boundary asset is no longer read. Catalogue holes are shaded as outside the park, consistent with point eligibility. Added two geometry regression tests. Debug manifest overrides retain the community loopback/emulator policy, also covering the MapTiler offline trial's local server.

Debug and release builds passed. Combined Android tests: 73 passed, one opt-in socket test skipped; server tests: 20 passed, three opt-in socket tests skipped. `:community:test` has no tests. Map filter Compose preview and native portrait/landscape catalogue-backed home rendering were inspected. Installed over existing app data without clearing it, recovered the Before a drive demo, and restored portrait. Evidence: `/private/tmp/safari-maplibre/merge-main-{checks.log,preview.log,native-portrait.png,native-landscape.png}`. Main itself remains unchanged; the resolution is pushed only to the PR branch.
