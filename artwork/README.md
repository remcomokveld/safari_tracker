# Safari Tracker branding

A hand-authored elephant mark in forest green, warm ivory and muted gold. The source is vector artwork; no raster-generation model or external artwork is used.

- `safari-icon.svg` and `safari-icon-512.png`: square launcher/store-artwork export.
- `safari-splash.svg` and `safari-splash-preview.png`: light launch composition.
- `safari-splash-night.svg` and `safari-splash-night-preview.png`: dark launch composition.
- `generate_branding.py`: shared path definitions generating the SVGs and Android vector resources under `app/src/main/res/drawable`.

Regenerate with:

```sh
python3 artwork/generate_branding.py
rsvg-convert -o artwork/safari-icon-512.png artwork/safari-icon.svg
rsvg-convert -o artwork/safari-splash-preview.png artwork/safari-splash.svg
rsvg-convert -o artwork/safari-splash-night-preview.png artwork/safari-splash-night.svg
```

Android 26+ uses adaptive launcher resources. Android 33+ also gets the monochrome mark for themed launchers. Foreground art fits the adaptive icon's central safe area; the launcher supplies the mask. The square export intentionally has no baked-in rounded corners.

## Launch behavior

MainActivity installs AndroidX's native splash before `super.onCreate`, using the static mark and background matching the app surface. `postSplashScreenTheme` applies the normal theme. The exit listener retains only the native overlay while the app/map draws behind it; there is no `setKeepOnScreenCondition` blocking first draw.

For an initial home map, remove the overlay immediately on the first `MapEvent.FrameRendered` whose mode is `RenderStats.Mode.Full`, after the desired style reaches `StyleLoadState.Ready`, initial local journal content is reflected, and the size-dependent initial camera fit is applied/reported. Partial frames and StyleLoaded alone do not qualify. The initial content check latches once; it does not constrain later starts, camera movements or resize.

Actionable preparation, restored capture and other non-map screens release immediately. A style/source or map-storage failure releases to the app's recovery UI. A typed **3.seconds maximum from overlay-provider attachment** prevents a missing/hung callback from trapping the user; it is a maximum, never a minimum branding delay. Early readiness is retained if the provider arrives later. Release is once per activity launch and never re-shows the overlay on camera movement, resize, retries or later styles. There is no exit animation or wait for fresh GPS, authentication, community sync, connectivity or all offline downloads. Android still controls process startup and the entrance transition.

The installed MapLibre Compose 0.22.0 SDK exposes Full/Partial in `RenderStats.Mode`; online 0.21 documentation lags the installed version. See the [MapEvent API](https://maplibre.org/maplibre-compose/api/lib/maplibre-compose/org.maplibre.compose.map/-map-event/index.html).

SVG/PNG splash files are design previews, not extra app screens. The actual runtime uses the vector resource and system splash API. See the [Android splash documentation](https://developer.android.com/develop/ui/views/launch/splash-screen) and [migration guide](https://developer.android.com/develop/ui/views/launch/splash-screen/migrate).

## Verification

Rendered and inspected the square/round launcher artwork and light/dark splash compositions. The rendered monochrome foreground's furthest opaque pixel lies 30.99 dp from center, within the 33 dp adaptive safe radius. Debug/release packaging and app lint are checked with:

```sh
./gradlew :app:assembleDebug :app:assembleRelease :app:lintDebug --offline
```

The app-wide lint run also exposed the existing CommunityJobsInitializer direct-dispatcher usage. It now uses the existing dispatcher-provider library for the same IO coroutine jobs. Android 26 retains a dark navigation-button backdrop; API 27+ uses light/dark themed contrast.

Native verification and timing evidence for the render-gated handoff are recorded in `work/full-map-splash.md`; SVG previews do not establish native launch behavior.
