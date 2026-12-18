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

MainActivity installs AndroidX's native splash before `super.onCreate`, using a static mark and background matching the app surface. The normal application theme is applied by `postSplashScreenTheme`. The exit listener removes the splash immediately when the first frame is available; there is no minimum display duration, keep-on-screen condition, separate splash activity, or wait for networking, maps, preparation or sync. Android still controls process startup and its system entrance transition.

SVG/PNG splash files are design previews, not extra app screens. The actual runtime uses the vector resource and system splash API. See the [Android splash documentation](https://developer.android.com/develop/ui/views/launch/splash-screen) and [migration guide](https://developer.android.com/develop/ui/views/launch/splash-screen/migrate).

## Verification

Rendered and inspected the square/round launcher artwork and light/dark splash compositions. The rendered monochrome foreground's furthest opaque pixel lies 30.99 dp from center, within the 33 dp adaptive safe radius. Debug/release packaging and app lint are checked with:

```sh
./gradlew :app:assembleDebug :app:assembleRelease :app:lintDebug --offline
```

The app-wide lint run also exposed the existing CommunityJobsInitializer direct-dispatcher usage. It now uses the existing dispatcher-provider library for the same IO coroutine jobs. Android 26 retains a dark navigation-button backdrop; API 27+ uses light/dark themed contrast.

Native launch timing has not been measured for this change: the shared emulator was reserved for the concurrent recording/notification milestone, so its installed app and active session were left untouched. The no-added-delay behavior is implemented directly in the splash exit listener; no runtime performance measurement is claimed by the SVG previews.
