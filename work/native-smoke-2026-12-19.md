# Current-schema native smoke test — 2026-12-19

Source `8012eb5` removes SQL schema migrations, legacy identity backfill and compatibility tests (ADR 0015). One current generated schema remains. Incompatible development builds may require clearing app data; ordinary current-schema persistence/retry remains supported.

Validation passes: 104 feature tests with real HTTP tests enabled, zero skips/failures/errors, debug/release assembly and app lint. Log: `/private/tmp/safari-current-schema-checks.log`.

## Native acceptance

Two independent ARM emulator installations, API 37 and API 36, used fresh app profiles under the user's reset authorization. Previously downloaded complete required-map packs were restored as a setup fixture; no new map download or provider traffic was needed. Fresh app databases reported schema version 1. A private local Ktor server and separate tester credentials were configured through the real tester-access forms, exercising Android Keystore storage.

- The app opens and renders prepared Kruger maps offline. Start safari asks for notification permission and starts the foreground simulated drive with visible route/current location.
- Select Lion in capture, kill the app process with SIGKILL, then reopen without resetting storage: the unfinished form retains the selected observation time/location and animal. Saving that recovered draft offline creates exactly one personal sighting, one ownership link and one outgoing snapshot.
- Reconnect through `adb reverse tcp:8788 tcp:8788` and the local loopback endpoint: actual Android WorkManager uploads the queued sighting and clears the outbox. The independent observer downloads it and exposes one Lion marker with the observation's age. The author retains one local marker rather than its cached echo.
- Stop the local server, disconnect both emulators and cold-open both apps: the author restores its active drive and sighting, and the observer still shows its cached Lion marker. No data reset occurs between save, process interruption, upload and offline reopening.
- The recording notification's Finish action opens the session confirmation. Keep recording retains the drive. Confirming Finish later ends recording while keeping the saved route and sighting.

Final read-only database snapshots: author has 1 personal sighting, 1 cached public sighting, 1 matching ownership link, 25 route points, 0 pending uploads and 0 active drives after confirmed Finish; observer has 0 personal sightings, 1 cached public sighting and 0 pending uploads. The local server contains one public observation. Both final stores use schema version 1.

The emulator host-gateway path initially timed out; the successful exchange used the explicitly verified adb reverse tunnel. No app workaround or hosted-server write was needed. This run does not qualify hosted HTTPS, physical radios/devices, background download quotas or partial map-transfer behavior. Map preparation used a complete local fixture rather than redownloading it.

Evidence directory: `/private/tmp/safari-native-acceptance/`, including `results.json`, final read-only database archives and `a-cold-offline.png` / `b-cold-offline.png`. The test drive was finished, app processes stopped, local server stopped, adb reverse tunnels removed, normal network settings restored, and the observer's original 900×1100 display override restored before stopping the task-owned emulators. Temporary local authentication files were removed.

The ARM-only debug APK for `8012eb5` was signature/ZIP/ABI verified, uploaded privately to Google Drive and checked against Drive's size/MD5/SHA-256 readback. Clear app data when moving from older incompatible builds; the uploaded APK intentionally provides no migration path.
