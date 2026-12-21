# First Still there? loop

Implemented the next planned milestone from ADR 0004 on current main `46910d3`. A cached public sighting exposes I can see it and I looked but couldn’t find it. The detail sheet retains original sighting time and separately shows latest shared positive and unsuccessful-search observation times. Negative reports add uncertainty; they do not remove or move the sighting. Queued reports are labelled Waiting to share and do not count as shared evidence. Personal-only species and isolated demos do not get these actions.

Each report commits to the normal SQLite journal with a stable UUID and typed ISO observation timestamp before network work. Acknowledgement marks the immutable local snapshot uploaded; incoming reports and their independent receipt-order cursor commit together. Summaries sort typed observation timestamps, including late arrivals. Both shared and pending evidence survive process death. The whole-outbox badge counts reports as updates, and foreground/background entry points share the existing coordinator. A failed sighting record cannot starve confirmations; access rejection, cancellation and server Retry-After stop the appropriate pass.

The shared Ktor OkHttp transport and server implement authenticated POST/GET /v1/confirmations. The server binds retry deduplication to the authenticated tester and never exposes that tester in the feed. Existing upload/download rate limits apply. It rejects unknown targets, noncanonical IDs, pre-sighting observations and times more than five minutes ahead. Duplicate payload retries acknowledge once; changed payloads/testers conflict. Cached page validation is atomic and rejects invalid cursor/sequence/identity changes.

Validation:

- All 143 feature tests and 27 server tests pass with COMMUNITY_HTTP_TEST=1, zero failures/skips. New coverage includes authenticated API statuses, immutable retry/reopen, unknown targets/bad times, real Ktor exchange, offline record reopen, uncertain acknowledgement, invalid-page rollback, distinct authenticated two-client HTTP exchange and retained offline summaries. Existing personal-species/demo/outbox and drive recovery tests remain intact.
- Debug/release builds with explicit -Psafari.abi=arm64-v8a and app lint pass.
- Compose Preview rendered and inspected the actual normal panel and 320dp/200% text pending/negative variant. Native normal-size sheet was also inspected; details scroll for constrained windows.
- API 37 ARM emulator: one intentional app-data clear for the new schema, then completed map content restored separately (no database/credential/report fixture imported). Configured encrypted access to an isolated updated loopback server and cached one synthetic public Lion sighting.
- Removed adb reverse and enabled airplane mode so even loopback was unreachable. I can see it saved locally, showed Waiting to share, and the server retained zero reports. After process termination/offline reopen, the pending badge and report remained, with no Last confirmed claim.
- Restoring the route/network shared exactly one seen report and preserved its observation time. Submitting the unsuccessful-search action produced one additional report; the server still contained exactly the original sighting. Shared positive and negative timestamps, with the uncertainty caption, survived another unreachable-server/offline cold reopen.
- All native data was confined to that isolated local server; no synthetic sightings or reports were published to the hosted service.

Rollout: deploy the server change before distributing this client, then intentionally clear Safari Tracker app data for the new current schema. No migrations, backfills or old-server fallback are included. The new client queries the confirmation feed and would retry against a server without it, so no hosted-ready phone build is claimed before deployment. Physical two-phone/background-OS acceptance remains separate. Marker fading/filtering by confirmation freshness, expiry, encounter grouping, production moderation and photo import remain later work.

Commits: 5cd79a1 (server/protocol), de8b104 (durable client/recovery), 0b5d36b (detail actions and previews), followed by this acceptance record.

## Integration with Android-only Kotlin/Compose Multiplatform

Merged main `a152e16` (PRs #14/#15) into PR #13. Confirmation code/resources now live in androidMain, host tests in androidHostTest and SQLDelight schema in commonMain. The detail panel reads the injected SafariConfiguration community endpoint; no removed variant resource or BuildConfig dependency is reintroduced. Main's optional developer-tools provisioning and debug/release configuration remain in place.

Post-merge validation: all 141 Android host tests and 27 server tests pass with HTTP enabled and zero skips. Debug and release builds with explicit arm64-v8a selection pass. Lint has 26 pre-existing UseTestContextIssue errors, reproduced on a clean checkout with exactly main's source tree; the confirmation test's additional occurrence was corrected to use inc.dna.coroutines.test.runTest. Existing preview/native evidence above predates this source-set integration; no new device-run claim is made for the merge.
