# Required offline preparation and default development replay

> The later user-requested Download all / Resume all follow-up supersedes the initial eight-separate-button start UX described below. It explicitly starts all listed sections sequentially while retaining every region and budget guard. See [Download all implementation](download-all-offline.md). Historical qualification measurements below are unchanged.


Branch `codex/required-offline-preparation`, based on local main `c0fbd84`, preserving local-only main decisions. `codex/minimal-sighting-details` remains intact and separate. No push, deployment or main integration.

## Checkpoints

- `09bd574`: normal preparation UI, required native runtime, actual-content readiness and new-drive guard; initial coverage/policy tests.
- `e5db8f6`: default debug foreground replay through normal storage, release separation, read-only native coverage probe and persistence tests.
- Final checkpoint records local dependency repair, legacy simulator bootstrap protection and qualified native evidence.

## Exact baseline and provider limits

`kruger-vector-roads-v1`, eight contiguous latitude bands south-to-north, full longitude 30.88–32.04 and latitude -25.54–-22.32. Each band downloads zoom 0–14 at the device's pixel ratio. Native source data overzooms to the existing home/capture maximum 16. This covers the whole bundled Kruger boundary with margin, independent of any visitor's route. Roads/paths, water, place labels and POIs use the existing bundled single-font Liberty vector style. No satellite or community authentication is required.

A whole bounding-box download through zoom 14 would exceed the provider's 3,000-tile per-download limit. OpenFreeMap explicitly permits multiple separate user-started downloads. Each section therefore has its own Download/Resume button; the app does not silently start a batch. Native qualification reported 1,590 / 1,574 / 1,589 / 1,574 / 1,590 / 1,579 / 1,582 / 1,577 tiles, respectively; logical resource sizes were 28,783,887 / 27,156,277 / 25,979,880 / 25,055,518 / 24,813,120 / 24,066,560 / 24,156,746 / 24,118,135 bytes. Every section is below 3,000 tiles and 50,000,000 bytes. The native downloader uses default concurrency and app-specific User-Agent. All resources, including fonts/icons/style/source dependencies, must be precise and complete before readiness.

Logical resources total 204,130,123 bytes, sharing many resources between regions. The complete native database snapshot occupied 48,865,280 bytes. UI conservatively asks users to allow up to 400 MB; each new section requires at least 60 MB free. No per-resource total-byte estimate is exposed by the SDK. Provider guards pause and refuse readiness if a limit is reached; they do not silently lower coverage.

Readiness checks current SDK packs, exact bounds/style/density/zoom definitions and stable identity, precise completion/resource counts, nonzero tiles/data, style bytes and database integrity. It never reads a saved Ready flag or relies on ambient cache. File identity/version keeps experiments from overwriting/removing required content. Downloading another section preserves completed packs; removal is explicit. There is no automatic refresh that invalidates otherwise usable packs while offline. Future baseline/style revisions require a new qualification and version policy; this milestone does not implement an automatic update service.

Official guidance checked during implementation:

- https://openfreemap.org/tos/ and https://openfreemap.org/quick_start/ — download limits and separately initiated regions.
- https://maplibre.org/maplibre-compose/offline/ — native complete resources, matching runtime/style URLs, durable packs and explicit resume after restart.

## Required flow

Fresh normal startup permits browsing and shows Prepare maps instead of Start safari until all sections are locally ready. The header also opens preparation. The full-screen scrollable preparation page supports individual download, pause/resume, progress, storage/network error recovery, retry opening, confirmed section removal and return to browsing. Release retains clearly isolated legacy practice access while preparing. Debug follows the later user correction: no chooser; its normal start uses normal storage and remains preparation-gated.

A wrapper guards new normal SafariState.start calls as well as the visible controls. It does not gate active drives or sighting saves. Loss/removal blocks the next new safari, while a contextual notice links an active drive to map review. No real drive/draft database was reset or replaced. Normal home and actual capture use the prepared vector runtime, including when satellite keys are present. Satellite experiments remain optional and separate. Release requests GPS permission in the context of Start safari; waiting/denied and confirmed outside-park states remain distinct. Debug needs no physical GPS permission.

## Default debug replay — latest user correction

ADR 0012 is owned by the overseeing chat on local main. The latest correction explicitly requires NORMAL database/sync behavior. This implementation uses the existing `safari` SQLite database, current migrations, SafariState/SafariDataSource writes, normal `real:` draft keys and ordinary species publishing rules. It does not change app ID, create a debug journal, or use DemoSnapshot as the drive journal. Legacy scenario/test snapshots remain stored and their helpers remain available internally.

Idle is fixed at the recorded Skukuza starting point (-25.005378, 31.5948369); the map still frames the full park. Start first verifies required maps, then starts a normal session and an actual debug-only `specialUse` foreground service with a development-replay notification. It never binds the GPS location service or registers FusedLocation callbacks. Release's service remains type location and release contains no replay service or special-use declaration.

Playback is deliberately **1× real time**. Every original interval and the five-hour span are retained, shifted once to the normal persisted session start. On restart, the service derives its next points from the normal journal's last committed Instant; due known asset fixes catch up, and normal SQLite timestamp uniqueness prevents duplicates. Repeated service starts keep one coroutine. Finish stops the service immediately and closes the ordinary session; idle returns to camp. An optional replay-session Instant in the EXISTING draft DataStore marks which normal session opted into playback; it is not a route journal. A pending-start Instant is written before normal SQL start so a crash between SQL commit and the completed marker can recover. Recovery requires the persisted pending intent, a matching camp first fix and a session start within one minute of that intent; unrelated existing drives are not inferred from location alone. Known failed starts clear their pending intent. Once begun, the bounded durable start transition survives cancellation of the idle Compose branch; map-storage opening waits at most ten seconds. Reopening does not reinterpret a pre-existing drive without that marker as simulated. Draft writes preserve the marker. Retained old fake-state files neither auto-start a second debug loop nor rewind the normal debug clock.

Public species captured through this flow use the normal public outbox; personal species stay personal. Native acceptance saved an Aardvark so no public test observation was sent to the hosted service. JVM persistence acceptance separately verifies public queuing and retry deduplication through the normal schema.

Platform guidance: https://developer.android.com/develop/background-work/services/fgs/service-types#special-use and https://developer.android.com/reference/android/content/pm/ServiceInfo . The special-use subtype describes developer-initiated local recorded-route playback. It is debug-only, with no claim of production/Play distribution approval. It is neither GPS tracking nor network data sync.

## Verification

Debug/release assembly and the full feature suite pass: 82 tests, 81 passed, one opt-in HTTP test skipped, zero failures/errors. New tests cover full-park band coverage and per-download tile budgets; missing/partial/wrong-version/imprecise/dependency-invalid packs; complete last-good packs during failed replacements; new-start gating versus active saving; normal SQLite reopen and duplicate-free replay; normal public/private outbox behavior; replay marker/draft reopen; recovery between SQL commit and replay-marker commit; and preservation without auto-running retained legacy playback state.

Native API 37.1 acceptance, without clearing application data:

- Genuine first install on existing `Medium_Phone_2`, same app ID and normal database name: usable map/preparation, no GPS or authentication prompt, no Start safari with missing maps. Native preparation portrait, landscape and compact (900×1100) inspected. Display settings restored and test emulator stopped.
- Existing `Medium_Phone`: downloaded all eight sections through separate UI actions. Interrupted section two by process death at 520/1,836 resources; reopened paused, resumed, and completed the SAME region. Completed packs survived subsequent cold starts; one required metadata identity per section.
- Cleared ONLY the native ambient cache, forced the map runtime offline, airplane mode on and Wi-Fi/data off. Cold starts rendered home and actual capture at Berg-en-Dal, Skukuza, Satara, Olifants, Letaba, Mopani, Shingwedzi, Punda Maria and Crooks Corner. Home probes use zoom 15 and capture fits reach zoom 16. Waited for rendered pixels rather than treating an early blank frame as evidence. Every final probe reported eight usable complete packs. The probe is debug-only/read-only and never starts a drive or writes sightings.
- Prepared offline launch offered Start safari. Actual foreground service reported `isForeground=true`, notification 1002, special-use type. Background playback advanced normal waypoints; force-stop/relaunch retained the same session/time prefix and resumed without duplicate timestamps. Current physical-location registrations contained no app request; earlier pre-migration GPS entries in dumpsys history were distinguished from active registrations.
- Selected Aardvark and closed the normal draft, removed required section eight through confirmation, returned to active drive and reopened the retained draft. Local save remained enabled and succeeded; Finish stopped the service. The next new-start landing required preparation. Restored section eight afterward.
- Read-only SQLite comparison found zero missing original waypoint/session rows. The original 239,276 waypoint rows were retained; two new normal sessions (including the final start-transition check) and one personal sighting were added. No public work was queued by the native test. Replay timestamp duplicates: zero. Normal public outbox behavior is covered by JVM tests.
- Removed a local required style dependency for a recovery check; startup reconstructed it from the bundled asset while offline. Map tiles and journal data were retained.

Evidence under `/private/tmp/safari-maplibre/`: `required-coverage-contact-sheet.png`; `qualified-site-{0..8}-{home,capture}.{png,json}`; `required-fresh-install.png`; `preparation-native-{portrait,landscape,compact}.png`; `preparation-cold-partial.xml`; `development-{idle,replay-track,capture}.png`; `development-{service,recovered-service}.txt`; `required-map-loss-{active-drive,draft,next-start}.png`; `required-offline-final-checks.log`; final offline start/finish evidence `development-final-{start,finished}.png` and `development-final-service.txt`. Compose previews: `PreparationPreview`, `PreparationShortPreview`, `MapPreparationNoticePreview` in the feature's render directory.

## Remaining limits and integration

No physical-device, reboot/low-memory sticky-restart, exhaustive POI correctness, disk-exhaustion injection, automotive runtime or two-tester community exchange acceptance is claimed. Force-stop recovery requires reopening Android's app normally. Downloads are process-owned native operations, not a new background WorkManager/foreground download service; interrupted downloads require Resume. Remote baseline refresh/replacement scheduling is future work; completed current packs are retained. Corrupt native database recovery may require deliberate removal/re-preparation; no automatic destructive repair is performed. Larger/new park geometry beyond these fixed bounds needs a newly qualified plan.

Integrate with the overseeing main's ADR 0012 correction and WORKSTREAMS ownership updates; do not replace local main with origin/main. Minimal sighting details remain a separate branch/review. Community/server/Railway code and SQL schema are untouched. No new ADR number was used by this workstream. Final emulator connectivity and display state are restored before handoff; the test-created normal personal sighting is retained rather than deleting journal records.
