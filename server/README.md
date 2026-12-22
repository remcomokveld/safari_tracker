# Community development server

Kotlin/JVM Ktor Netty with SQLite. The `community` module shares protocol models, the species catalogue and Ktor client with Android. Timestamps use `kotlin.time.Instant` and ISO strings in HTTP/SQLite. The deployment is invite-only: all `/v1` endpoints require an individual tester bearer token. `/health` is public.

## Build and issue tester access

From the repository root with JDK 17:

```sh
./gradlew -p server-build :server:installDist
mkdir -p /tmp/safari-community-config
server/build/install/server/bin/server issue-token alice /tmp/safari-community-config/testers.json
```

The command prints a random 256-bit token once. Give it privately to that tester. The credential file stores only its SHA-256 hash, tester ID, enabled flag and optional ISO `expiresAt`. Tokens never go into the APK, source control or Docker image. Use a unique ID per tester; for a replacement, revoke the old ID and issue a fresh ID.

The standalone JVM build reuses the same modules/version catalogue and needs no Android SDK or Mapbox credentials. The full Android repository build remains supported.

## Local run and Android setup

```sh
TESTER_TOKENS_PATH=/tmp/safari-community-config/testers.json \
  server/build/install/server/bin/server /tmp/safari-community.sqlite 8787
```

Local runs default to loopback. During early development, schema changes may require clearing app and server data; only the current schema is supported ([ADR 0015](../adrs/0015-current-schema-only-during-development.md)). Ordinary recovery tests still reopen current-schema storage without resetting it. Reset incremental client caches along with an intentionally reset server when needed.

Install the Android debug build. Open its separate **Safari tester access** launcher entry, enter your HTTPS server URL and token, then choose Save access. For an emulator/local server, `http://10.0.2.2:8787` is allowed. For USB hardware, `adb reverse tcp:8787 tcp:8787` allows `http://127.0.0.1:8787`. Cleartext credentials are accepted only for the loopback/emulator development hosts. Hosted testing requires HTTPS ingress.

Debug builds default to `https://safari-community-testing.up.railway.app`. Override `SAFARI_COMMUNITY_BASE_URL` in user `~/.gradle/gradle.properties` for a local server. An optional `SAFARI_COMMUNITY_TESTER_TOKEN` property provisions the encrypted access repository on first launch. This embeds the token in the personal debug APK and generated build files: keep those artifacts private and never commit credentials. Without the property, use the separate tester-access screen. Existing settings, paused credentials and retry deadlines win over build defaults. Clearing access remains effective on later launches; change credentials through tester access rather than reinstalling or clearing app data. Release builds omit the token field and provisioning implementation and keep sync disabled.

Android stores credentials and pause/retry state as AES-GCM ciphertext in `noBackupFilesDir`, with the encryption key in Android Keystore. Tokens are not restored into the form or saved-state bundles; the setup window blocks screenshots. Capture/map screens contain no access or sync prompts. Local saves, drafts and demo isolation remain independent of credentials. The release build omits this setup activity and still has community sync disabled.

A missing/rejected token leaves outgoing work queued. HTTP 401/403 pauses that credential generation until new access is saved. HTTP 429 stops the pass and persists the `Retry-After` deadline; WorkManager can wake later than the deadline, but does not send requests before it. Both numeric delays and HTTP dates are supported. Saving a replacement schedules new work; stale responses cannot pause the new credentials.

## Revoke access

```sh
server/build/install/server/bin/server revoke-token alice /tmp/safari-community-config/testers.json
```

The server rereads the file on each authentication attempt, so atomic revocation is immediate. A missing/malformed file fails closed. Mount the **directory**, not an individual file, when using Docker, so atomic replacement of `testers.json` becomes visible inside the running container. An optional `expiresAt` timestamp can be included when preparing credential entries. Revocation does not delete published sightings or a tester's personal data.

## Timestamped sighting confirmations

Authenticated `POST /v1/confirmations` accepts `{id, sightingId, kind, observedAt}`. Both IDs are canonical UUID strings; `kind` uses the enum entry names `Seen` or `NotFound`, and `observedAt` is ISO 8601. The target must already be a public sighting. Observations cannot predate their sighting or be more than five minutes ahead of the server clock. Reports use the same per-tester upload limit as sightings.

Identical ID/payload/tester retries return 200 after the initial 201. A changed payload or tester returns 409; an unknown sighting returns 404. Reports are immutable and never delete or alter the original sighting. Authenticated `GET /v1/confirmations?after=N&limit=100` returns sequenced report metadata and a next cursor, not tester identities or credentials. Observation and server receipt timestamps remain separate so a late offline upload does not become a fresh observation.

Deploy this server version before distributing the confirmation-capable app. That app expects both sighting and confirmation feeds; the previous server has no confirmation endpoint. The unreleased app schema adds current confirmation tables directly and requires an intentional app-data reset rather than migrations. Native and JVM acceptance use isolated local current-schema servers; do not confuse that with hosted deployment acceptance.

## Docker image

```sh
docker build -f server/Dockerfile -t safari-community:dev .
docker run --rm --name safari-community --memory=512m \
  -p 127.0.0.1:8787:8080 \
  --mount type=volume,src=safari-community-data,dst=/data \
  --mount type=bind,src=/tmp/safari-community-config,dst=/config,readonly \
  safari-community:dev
```

Prepare `testers.json` using the operator command above first. The hash file and its parent directory must be readable by UID 10001. The operator command writes readable hashes; the original bearer token is never in the file. Missing credentials prevent startup, including in Docker.

The multi-stage build runs server tests on JDK 17, then packages only the application distribution and Java 17 JRE, running as UID/GID `10001:10001`. The source-only Docker context excludes runtime configuration, local databases, caches, Android SDK configuration and Mapbox credentials. The launcher defaults to a 60% heap ceiling with exit on out-of-memory.

Keep the named volume when replacing a container. Use one server instance per SQLite database volume. Bind-mounted data directories must be writable by UID 10001. Authentication/rate limits do not provide database availability or backups. The examples publish HTTP to this computer only; a hosted deployment must supply HTTPS ingress. Optional catalogue JSON can be placed in the same read-only config directory and enabled with `-e CATALOGUE_PATH=/config/catalogue.json`.

```sh
curl --fail http://127.0.0.1:8787/health
bash server/scripts/docker-smoke.sh safari-community:dev
```

The smoke script creates an isolated token, container and volume. It verifies unauthenticated rejection, authenticated retries, persistence after replacement, non-root execution, an overridden port, a read-only catalogue and live revocation. Temporary resources are removed automatically. The Dockerfile supports Buildx platform selection; native Linux/ARM64 is the tested development target.

## Limits and runtime settings

For non-local invite-only testing, see [Railway configuration and provisioning](../.railway/README.md). Its first-start hash bootstrap persists credentials on the data volume and preserves later revocations. The default local image remains non-root; the Railway entrypoint prepares a root-owned mount before dropping JVM privileges.

Ktor applies separate per-tester buckets of **200 upload requests/minute** and **120 download requests/minute**, plus a coarse **2,000 requests/minute** admission bucket before authentication (health costs zero). The 200-request burst allows the existing 100-sighting offline batch and retries. Exhaustion returns 429 with `Retry-After`. Identity comes from a verified token, never a client-supplied identity or forwarded-IP header. Rate state is in memory and resets on restart; distributed quotas and edge DDoS protection remain later work. These controls limit access/spam; truthful sighting reporting and moderation are separate concerns.

| Variable | Local default | Image default |
| --- | --- | --- |
| `BIND_HOST` | `127.0.0.1` | `0.0.0.0` |
| `PORT` | `8787` | `8080` |
| `DATABASE_PATH` | `community.sqlite` | `/data/community.sqlite` |
| `TESTER_TOKENS_PATH` | `testers.json` | `/config/testers.json` |
| `CATALOGUE_PATH` | Bundled baseline | Bundled baseline |
| `TESTER_BOOTSTRAP_JSON` | Unset | Unset; optional hash-only first-start seed |

Positional `[database-path] [port] [catalogue-json-path]` arguments override those corresponding environment values. Invalid settings fail before serving. Missing database parent directories are created. `/health` is a liveness check, not a continuous database-write probe.

## Protocol and catalogue

Authenticated POST `/v1/sightings` accepts exactly `id` (canonical UUID), `speciesId`, ISO `observedAt`, `latitude` and `longitude`. Codes: 201 created, 200 identical retry, 409 immutable-ID conflict, 400 invalid metadata/species, 401 missing/rejected access and 429 rate limited. `receivedAt` is assigned independently. No visibility field, drive/draft ID, photos or confirmations are accepted.

Authenticated GET `/v1/sightings?after=0&limit=100` returns `items` and `nextCursor`. Items add `sequence` and ISO `receivedAt`. Limits are 1–100. Sequence orders receipt independently of observation time. Persist each page and cursor atomically.

Public species remain lion `077`, leopard `070`, elephant `007`, buffalo `004`, cheetah `040`, African wild dog `011` and serval `113`, all prefixed `ZAF-KNP-MAM-`. All others, including both rhino IDs, remain personal.

Authenticated GET `/v1/parks/ZAF-KNP/catalogue?afterRevision=1` returns the versioned snapshot or 204 when unchanged. The shared baseline is `community/src/commonMain/composeResources/files/park-catalogue.json`. To serve an update, increase its revision, retain species IDs, set ISO `publishedAt`, and configure `CATALOGUE_PATH`. The server validates it on startup; restart to load a changed catalogue. Invalid snapshots never replace the app's durable last-good cache.

The offline cached feed remains `SafariGraph.safariDataSource.communitySync.cachedFeed()`; `refreshState()` exposes the cursor and typed refresh time. MapLibre migration/tile hosting remains separate work. ADRs 0009/0010 record the protocol and reference-data decisions.

## Validation

```sh
COMMUNITY_HTTP_TEST=1 ./gradlew -p server-build :server:test :server:installDist
COMMUNITY_HTTP_TEST=1 ./gradlew :server:test :features:safari:testDebugUnitTest :app:assembleDebug :app:assembleRelease
```

In-process server tests cover authentication, revocation, expiry, identity-scoped quotas, body/species validation and immutable retries. Opt-in socket tests exercise the actual Ktor client. Android JVM tests cover encrypted storage reopen/tamper detection, durable pause/deadlines, stale-response protection and preservation of queued sightings. Android Keystore and the debug provisioning screen require device validation; JVM crypto checks do not establish hardware-backed key behavior.

Tester-access validation checkpoint: all 20 server tests and 55 Android feature tests pass with real socket tests enabled; debug and release APKs build. The Linux/ARM64 Docker smoke test passes authenticated retries, unauthorized rejection, volume recovery and live revocation. Test credentials and containers are isolated and removed. Android Keystore/device-screen validation remains a device QA step.
