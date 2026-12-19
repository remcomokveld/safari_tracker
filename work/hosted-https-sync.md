# Hosted HTTPS first-refresh correction

The Android debug build reproduced the phone's Waiting to retry / No community update yet state on a fresh API 37 ARM emulator profile. Sanitized debug diagnostics identified Android's CertificateException requiring hostname-aware certificate validation. The debug network-security config includes domain rules for local HTTP; the CIO handshake called the hostname-unaware trust-manager overload.

The shared Ktor transport now uses its OkHttp engine with default platform certificate and hostname verification. No trust override, schema change, data reset on launch, retry change or server change is part of the fix. Debug diagnostics log exception types and stack frames, plus a fixed allowlisted description of this error; exception messages, headers, credentials and response bodies are omitted.

Validation:

- Debug and release assembly and application-context debug lint pass. Standalone feature lint reports existing resource/API errors because its minimum SDK differs from the application context; it is not claimed to pass.
- All 110 feature tests and 23 server tests pass with COMMUNITY_HTTP_TEST=1 and zero skips, covering actual HTTP exchange, access handling and durable retry/reopen behavior.
- Fresh emulator app data was intentionally cleared for first-launch acceptance, separately from recovery testing. The unchanged hosted HTTPS endpoint and private tester provisioning completed both initial community workers successfully. The UI showed Synced, with no CommunitySync exception diagnostics.
- After disabling connectivity and terminating/reopening the app, the details showed Offline and retained the last successful community update. No test sightings were published to the hosted server.
- APK signature verification passes. Native ABI and uploaded private Drive artifact verification are required before delivery.

This is hosted Android-emulator acceptance. Physical-phone confirmation remains outstanding. No database migration or server deployment is required.

## Phone failure follow-up

The user reports sync still failing after the APK update. Do not treat emulator success as a resolution of that report. The hosted environment remains healthy, and an upgrade preserving the emulator's existing app data also syncs successfully.

Debug builds now expose a selectable `HTTPS diagnostics 2 · OkHttp` section in the existing sync dialog. It retains the most recent worker result, ISO timestamp, endpoint hostname, retry attempt, exception types and three stack frames in private app preferences. Only an exact transport-generated `Community HTTP NNN` message is allowed; arbitrary exception messages and cause messages are excluded. Release builds neither collect nor display diagnostics. No reset is required to install this update.

Debug/release builds and app lint pass. All 112 feature tests pass with HTTP enabled, including two privacy regressions for exception and cause messages. The native dialog was inspected, a manual hosted refresh completed, and the same diagnostic timestamp survived process termination/reopen. The actual phone failure still needs its diagnostic result.
