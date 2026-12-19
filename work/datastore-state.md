# DataStore-only application state

The user requested DataStore exclusively for non-database persisted application state. A source audit found one SharedPreferences consumer (community diagnostics), plus custom state files for map requests, encrypted tester access and build-provisioning completion. Existing draft/demo/catalogue/fake-location repositories already used the typed DataStoreProvider.

All four exceptions now use DataStore. Diagnostics, map requests and provisioning reuse the application-scoped typed provider. Specs can exclude device-specific state from backup; these three use noBackupFilesDir/datastore. Credentials retain their Android Keystore-backed AES-GCM serialization, now as a DataStore Serializer rather than a custom atomic-file implementation, in the same no-backup directory. Read/write APIs suspend; no runBlocking bridge or preference migration is added. Default backup behavior for existing specs is unchanged.

There are no app source SharedPreferences calls or custom atomic state writers left. Map content, styles and SDK/native databases keep their existing formats. Debug status exports are artifacts, not state read by the application. Server operator configuration is outside the Android state policy. AGENTS.md and ADR 0017 record the preference for future work.

Use an intentional app-data clear for this development build. Old preference/custom-file state is not imported or backfilled. This is distinct from the normal recovery tests below, which reopen current DataStore storage without a reset.

Validation:

- Debug/release assembly and app lint pass. All 122 feature tests, two foundation serializer tests and 23 server tests pass (147 total, HTTP enabled, zero skips).
- Actual DataStore scopes are cancelled/joined before reopening the same paths. Regressions verify map selection, pause, permanent errors, replacement generations, diagnostic updates, provisioning completion, encrypted credentials, ISO retry deadlines, retained access after failed updates and tamper rejection. A framework test verifies no-backup file placement for device-only specs.
- Fresh API 37 ARM profile, intentionally cleared once for the new format: Android Keystore provisioned encrypted DataStore credentials, the provisioning marker committed, and hosted HTTPS community sync succeeded. The credential file did not contain the tester token; only safe boolean/length assertions were printed.
- A subsequent cold offline launch retained credentials and the DataStore provisioning marker. An intentionally restored completed-map fixture plus a seeded DataStore map request completed all eight already-saved sections without provider downloading; Start safari remained available. Diagnostic DataStore state was also retained. No app-data reset occurred during this recovery check.
- Clearing access through Tester access, terminating the process and reopening left Community sync at Connection needed. The DataStore marker prevented automatic reprovisioning; clearing credentials writes encrypted null. No hosted test sightings were published.

Physical-device confirmation remains separate. No server changes, database migrations, custom-file imports or legacy preference compatibility tests are part of this change. Delivery uses a signature/ABI-verified ARM-only APK uploaded privately to Google Drive with metadata/checksum readback.
