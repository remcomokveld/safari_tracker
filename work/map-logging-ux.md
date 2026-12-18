# Adaptive map and logging milestone

Integrated locally into `main` on 2026-12-17 at the user’s request, by fast-forward from `5bcd5f8` through feature head `80d1a41`. No push or deployment was performed. The community-sync branch was not included.

## Commits

- `abc5dff` — adapt home chrome and sighting form to short windows.
- `381a44d` — keep overlays clear and fix native marker lifecycle attachment.
- `5a6c149` — record validation and existing ADR implementation notes.
- `2975414` — record AAOS as a target and Android Auto as a possible follow-up.
- `80d1a41` — dim map surroundings outside Kruger.

## Behavior

Home uses one header row when available height is below 480 dp. In narrow windows the demo label becomes “Demo”; scenario/exit controls retain their touch targets. Safe drawing insets apply to the whole home surface. Attribution has a dedicated clear strip beneath the floating Log and quieter Finish actions. Filters scroll horizontally, with Fit drive alongside them. There is no scale bar or permanent home bottom panel.

Capture keeps one continuous scrolling form with separate route-map, timeline/range, and location/stop items. Short windows use a 128 dp route preview and tighter spacing. Animal selection, Show earlier, and the recent-range shortcut remain reachable by scrolling; Save stays visible. Draft identity and durable input handling are unchanged. Route fitting now reacts to measured size and density changes, rather than only route endpoint changes.

Opening the recorded-drive demo reproduced a pre-existing Mapbox/Compose view-annotation crash: `Composed into the View which doesn't propagate ViewTreeLifecycleOwner`. The presentation adapter now supplies owners before attachment, uses nonzero initial bounds until Compose reports actual size, inherits composition locals, and removes/disposes annotations explicitly. Marker placement keeps the latest-location dot clear on short maps. Collision hiding remains the existing behavior; this milestone does not introduce clustering.

## Native rendering check

Ran the actual debug APK on the existing `Medium_Phone` emulator, API 37.1, density 420:

| Surface | Size | Result |
| --- | --- | --- |
| Home and capture | 1080 × 2400 px, approximately 411 × 914 dp | Full drive, latest dot, icons, form selection, timeline, saving inspected |
| Home and capture | 2400 × 1080 px, approximately 914 × 411 dp | Compact header, clear attribution/actions, scrollable route/timeline inspected |
| Home and capture | 840 × 1050 px, 320 × 400 dp | Header, filters/Fit drive, floating actions, animal picker, Show earlier and Save inspected |

The compact case used a temporary display-size override, not Android multiwindow. Display size, density, accelerometer rotation and user rotation were verified restored to their original values: physical 1080 × 2400, density 420, accelerometer rotation 0, user rotation 0. No app data was cleared. Real drives were not edited; all recording checks used isolated demo state. The emulator ends on the original Before a drive demo scenario.

Native captures are local review artifacts in `/private/tmp/safari-map-ux/`:

- `final-home-portrait.png`, `final-home-landscape.png`, `final-home-compact.png`
- `form-portrait.png`, `form-landscape-top.png`, `form-landscape-timeline.png`
- `final-form-compact-top.png`, `final-form-compact-timeline.png`
- `draft-edited-before.png`, `draft-edited-after.png`
- `final-overview-portrait.png`, `final-overview-landscape.png`

These PNGs are not checked into Git. They are available in the current shared machine's temporary directory for review. The form captures precede the final home-marker placement change; the capture form source did not change afterward.

## Camera check

The existing full-park minimum zoom, no-panning behavior at minimum, and bounding-box center clamp after zooming in were inspected and retained. Portrait/landscape resizing recalculated the overview minimum; temporary diagnostics reported approximately 6.725 and 4.891 respectively. A swipe at the portrait overview minimum produced a pixel-identical central map region (1080 × 1460 px). Native double-tap zoom and subsequent panning worked. Fit drive restored the full track. The recording preview's missing size dependency was fixed; drive fitting also reserves more room for short-window actions. No new camera constraint model was introduced.

## Recovery check

Selected Lion, expanded the recent range to 20:18–21:18, and moved observation time to 20:53. A force-stop and fresh launch restored all three values, including the same route coordinates. Saving that recovered draft and restarting again returned to home. Read-only inspection of the isolated demo snapshot confirmed four sightings (three seeded plus the new observation) and exactly one applied operation. The existing real-storage tests cover reopening SQLite, interrupted/retried writes and deduplication.

## Automated checks and previews

`./gradlew :features:safari:testDebugUnitTest :app:assembleDebug` passed: 40 feature tests, zero failures/errors. `git diff --check` passed. Existing compiler warnings remain, including Mapbox composable-target/delicate-API warnings; no dependency or build configuration was changed.

The installed Compose preview CLI rendered and the agent inspected `SightingMarkersPreview`, `DemoModeBannerPreview`, and `ShortWindowDemoBannerPreview`. Final marker and short-banner PNGs are under `features/safari/build/compose-previews/renders/`. Native screens above provide the full-screen evidence; component previews do not verify Mapbox runtime lifecycle behavior.

## Integration notes

Changes are confined to six Compose/map Kotlin files and documentation. No database, sync, repository, server, sharing UI, or persistence-contract changes are required. Existing ADRs 0005, 0006, and 0008 contain implementation/verification updates; no new ADR number or cross-workstream architectural decision is needed. Integrate the source commits in order and rerun the combined workstream checks. Recheck the annotation adapter when upgrading Mapbox or Compose, as it handles the reproduced library lifecycle incompatibility.

## Subsequent target clarification

The user also intends the app to work well on AAOS, and possibly Android Auto. This milestone verified phone-emulator landscape and compact rendering only; it did not establish AAOS or Android Auto support. Treat AAOS as a product target in subsequent UI work. The overseeing chat should coordinate parked versus in-motion behavior, category eligibility and distribution, then record the automotive architecture decision. Do not assume that the current Compose activity can be projected through Android Auto.

Official references checked on 2026-12-16: [Android for Cars overview](https://developer.android.com/training/cars), [Car App Library](https://developer.android.com/design/ui/cars/guides/foundations/cal), and [project setup for shared Android Auto/AAOS services](https://developer.android.com/training/cars/apps/library/set-up-project).

## Outside-park scrim follow-up

Added the user's requested visual focus treatment: a world polygon with Kruger cut out, rendered as a 40% black fill below route/location layers. The existing boundary asset has one counterclockwise outer ring; the mask reverses it for the hole. The faint interior park fill was removed. No camera, gesture, persistence, or automotive integration behavior changed.

`:app:assembleDebug` and `git diff --check` passed. Inspected actual native Mapbox rendering at portrait, landscape, and 320 × 400 dp compact sizes. Captures are `/private/tmp/safari-map-ux/scrim-portrait.png`, `scrim-landscape.png`, and `scrim-compact.png`. Display size and rotation were restored automatically; no app data was cleared. This is a visual-only follow-up, so no additional unit tests were introduced.

## Main integration — 2026-12-17

Reviewed the feature diff and confirmed the main checkout was clean and a direct ancestor. Fast-forwarded main through `80d1a41` without conflicts. Ran `./gradlew :features:safari:testDebugUnitTest :app:assembleDebug` in the main checkout: successful build, 40 tests, zero failures/errors. Updated WORKSTREAMS to mark the milestone integrated. The previous native rendering/recovery evidence remains applicable because integration did not change source code. No remote update or community-sync integration was performed.

## System-bar contrast follow-up — 2026-12-18

The phone screenshot exposed the light platform window background behind transparent system bars while Compose rendered a dark header. The activity now wraps all app content in a full-size Material surface, painting the inset areas and supplying the matching content color. System bar icon appearance follows the system theme through a Compose side effect, including in-place configuration changes. The same root content color fixes the unreadable black text in the dark outside-Kruger card.

The debug build passed. Native API 37.1 checks covered dark/light portrait, dark landscape, and a live theme switch with the app process unchanged. Inspected the real-mode dark home card as well. Captures are in `/private/tmp/safari-system-bars/` (`dark-portrait.png`, `light-portrait.png`, `dark-landscape.png`, `dark-real-home.png`). Restored the emulator's light theme, portrait rotation and original demo scenario; no app data was cleared. Packaged the same source for 32/64-bit ARM phones using a temporary ABI-filter init script. This follow-up is on `codex/system-bar-contrast`, based on integrated main `6220931`; it is not yet merged into main.
