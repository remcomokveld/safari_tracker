# Local community metadata development

From the repository root, using Python 3 (standard library only):

```sh
python3 server/community.py --database /tmp/safari-community.sqlite --port 8787
```

Keep this SQLite file between runs. The server listens on `127.0.0.1:8787` only. This server has no accounts or authentication and must stay local. Use test sightings, not sensitive real records.

Build and run the Android debug app on an emulator. Debug resources configure `http://10.0.2.2:8787`; new eligible real-mode sightings queue locally and upload when WorkManager schedules network work. Demo sightings never upload. To test on USB hardware, use `adb reverse tcp:8787 tcp:8787` and a local debug resource override to `http://127.0.0.1:8787`. Release has an empty endpoint. Never clear application data for testing. Do not change/reset server databases underneath an existing cache; v1 assumes a stable server history.

```sh
python3 -m unittest discover -s server -v
COMMUNITY_HTTP_TEST=1 ./gradlew :features:safari:testDebugUnitTest :app:assembleDebug --offline
```

The opt-in Kotlin HTTP test starts an isolated Python server and uses a temporary SQLite file. Without the environment flag, that one test is skipped. Other tests exercise durable outbox reopen, acknowledgement loss, species policy, migration, demo isolation and cache recovery. The HTTP test needs loopback networking and `python3` on PATH.

POST `/v1/sightings` JSON has exactly `id` (canonical UUID), `speciesId` (catalog ID), `observedAtMillis` (UTC Unix milliseconds), `latitude`, `longitude`. No visibility field, drive ID, draft ID, photos or confirmations. Codes: 201 created, 200 identical retry, 409 ID/payload conflict, 400 invalid metadata/species. The server assigns `receivedAtMillis` independently.

GET `/v1/sightings?after=0&limit=100` returns `items` and `nextCursor`. Each item adds `sequence` and `receivedAtMillis` to the POST fields. Limit is 1–100. Persist each page with its cursor atomically; request the next page after its cursor. Empty pages keep the supplied cursor. Ordering uses server sequence, never observation time.

Public catalog: lion `077`, leopard `070`, elephant `007`, buffalo `004`, cheetah `040`, African wild dog `011`, serval `113`, all with prefix `ZAF-KNP-MAM-`. All other IDs, including black rhino `021` and white rhino `141`, are rejected even if a client claims they are public.

Offline presentation interface: `SafariGraph.safariDataSource.communitySync.cachedFeed()` returns a SQLDelight-backed Flow of cached rows, ordered by observation time. `refreshState()` exposes `cursor` and nullable `refreshedAtMillis`. Presentation integration and merging authors' own sightings are future work; no Compose changes are included here. ADR 0009 records deployment and protocol limitations.

Validation checkpoint (2026-12-16): 46 feature JVM tests passed, including all six community tests with the local HTTP test enabled; three Python server tests passed. Debug and release APK assembly passed. The packaged release resources contain an empty community endpoint. Storage tests reopen files after uncertain acknowledgements and after forced outgoing/cache insert failures, verifying transaction rollback and retry recovery. Android WorkManager timing, reboot and actual process-kill behavior have not been exercised on a device.
