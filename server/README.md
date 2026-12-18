# Local community metadata development

The Kotlin/JVM server uses Ktor Netty and SQLite. The `community` module shares the protocol, explicit public-species catalog, and Ktor client with Android. All timestamps are `kotlin.time.Instant` values, serialized as ISO 8601 strings in HTTP and SQLite. There is no Python runtime requirement.

From the repository root, using the project's Gradle/JDK setup:

```sh
./gradlew :server:run --args="/tmp/safari-community.sqlite 8787"
```

A standalone JVM build is available without the Android SDK or Mapbox credentials:

```sh
./gradlew -p server-build :server:test :server:installDist
```

It reuses the same `community` and `server` modules and version catalogue, with JDK 17. The generated launcher is `server/build/install/server/bin/server`.

Keep this SQLite file between runs. Local runs default to `127.0.0.1:8787`. This server has no accounts or authentication and must stay local. Use test sightings, not sensitive real records.

Build and run the Android debug app on an emulator. Debug resources configure `http://10.0.2.2:8787`; new eligible real-mode sightings queue locally and upload when WorkManager schedules network work. Demo sightings never upload. To test on USB hardware, use `adb reverse tcp:8787 tcp:8787` and a local debug resource override to `http://127.0.0.1:8787`. Release has an empty endpoint. Never clear application data for testing. Do not change/reset server databases underneath an existing cache; v1 assumes a stable server history. This unreleased community schema is defined directly with ISO text timestamps; no compatibility migration from the earlier numeric development schema is included.

```sh
COMMUNITY_HTTP_TEST=1 ./gradlew :server:test :features:safari:testDebugUnitTest :app:assembleDebug :app:assembleRelease
```

Server route tests use Ktor's in-process test engine. The opt-in HTTP tests start isolated Ktor Netty servers with temporary SQLite files and loopback sockets. Without the environment flag, socket tests are skipped; storage and in-process HTTP tests still run. No test touches personal application data. Tests cover storage reopen, lost acknowledgements, concurrent duplicate retries, exact ISO/nanosecond storage, the complete species catalog, invalid timestamps, incremental downloads and demo isolation.

POST `/v1/sightings` JSON has exactly `id` (canonical UUID), `speciesId` (catalog ID), `observedAt` (ISO 8601 timestamp), `latitude`, `longitude`:

```json
{"id":"00000000-0000-4000-8000-000000000001","speciesId":"ZAF-KNP-MAM-077","observedAt":"2026-12-17T10:00:00.123456789Z","latitude":-24.9,"longitude":31.5}
```

There is no visibility field, drive ID, draft ID, photo or confirmation. Codes: 201 created, 200 identical retry, 409 ID/payload conflict, 400 invalid metadata/species. The server assigns `receivedAt` independently. Equivalent ISO offsets represent the same Instant for duplicate detection. Numeric timestamps and timestamps without a UTC offset are rejected.

GET `/v1/sightings?after=0&limit=100` returns `items` and `nextCursor`. Each item adds `sequence` and ISO `receivedAt` to the POST fields. Limit is 1–100. Persist each page with its cursor atomically; request the next page after its cursor. Empty pages keep the supplied cursor. Ordering uses server sequence, never observation time.

Public catalog: lion `077`, leopard `070`, elephant `007`, buffalo `004`, cheetah `040`, African wild dog `011`, serval `113`, all with prefix `ZAF-KNP-MAM-`. All other IDs, including black rhino `021` and white rhino `141`, are rejected even if a client claims they are public.

Offline presentation interface: `SafariGraph.safariDataSource.communitySync.cachedFeed()` returns a SQLDelight-backed Flow of cached rows, ordered by typed observation time. `refreshState()` exposes `cursor` and nullable `refreshedAt`. Cached `observedAt`, `receivedAt` and `refreshedAt` are all Instants. Presentation integration and merging authors' own sightings are future work; no Compose changes are included here. ADR 0009 records deployment and protocol limitations. WorkManager timing, reboot and actual process-kill behavior have not been exercised on a device.

Validation checkpoint (2026-12-18): all 47 Android feature tests and five Ktor server tests pass with socket integration enabled. Debug and release APK assembly pass. The documented `:server:run` command was smoke-tested against the loopback incremental-feed endpoint.


## Versioned park catalogue

The shared canonical baseline is `community/src/main/resources/park-catalogue.json`. It supplies park ID/name, map centre and GeoJSON boundary, species metadata, featured ordering and the fixed public-species list. The app ships this snapshot, then atomically caches validated newer revisions in its dedicated `park-catalogue` DataStore. No connection is required to record or browse local data.

GET `/v1/parks/ZAF-KNP/catalogue?afterRevision=1` returns the current snapshot, or **204 No Content** when the revision matches. All catalogue timestamps are ISO strings. Invalid revisions return 400. Supported schema version is 1.

To serve a local update, copy the baseline to a local JSON file, increase `revision`, update ISO `publishedAt`, and edit the required metadata. Retain all existing species IDs. Run:

```sh
./gradlew :server:run --args="/tmp/safari-community.sqlite 8787 /tmp/park-catalogue.json"
```

The configured snapshot is validated at startup. Restart the development server after editing it. Catalogue updates cannot change the seven public species or enable rhino publishing. Unsupported schemas, malformed geometry, missing IDs and rewritten revisions are rejected. WorkManager refreshes quietly; failures leave the last good data usable and do not prevent sighting uploads. Release sync remains disabled.

The title, map outline/centre, point-in-polygon eligibility and featured picker ordering use the cached snapshot. Demonstrations use the bundled snapshot. ADR 0010 records the contract and limitations.

Catalogue validation checkpoint: 50 feature tests and nine server tests pass with socket integration enabled, plus debug/release APK assembly. Compose title and picker previews were rendered and inspected. The APK contains the shared baseline; the original species and boundary data are preserved. Native Mapbox/device scheduling checks remain outside this validation.


## Runtime configuration

| Variable | Local default | Purpose |
| --- | --- | --- |
| `BIND_HOST` | `127.0.0.1` | Interface on which Ktor listens |
| `PORT` | `8787` | HTTP port, 1–65535 |
| `DATABASE_PATH` | `community.sqlite` | SQLite path; missing parent directories are created |
| `CATALOGUE_PATH` | Unset | Optional validated catalogue JSON; otherwise use the bundled baseline |

The existing positional arguments `[database-path] [port] [catalogue-json-path]` override corresponding environment values. Invalid settings fail before the listener starts. `GET /health` returns `ok` after startup; it is a liveness check, not a continuous database-write check.


## Docker image

Build from the repository root (Docker BuildKit is required):

```sh
docker build -f server/Dockerfile -t safari-community:dev .
```

The multi-stage build runs server tests and creates the Gradle application distribution using JDK 17. The runtime contains only the application distribution and a Java 17 JRE, running as UID/GID `10001:10001`. Android sources, SDK configuration, Mapbox credentials, local databases and Gradle caches are excluded from the build context.

Run with a named volume and a port published only to this computer:

```sh
docker run --rm --name safari-community --memory=512m \
  -p 127.0.0.1:8787:8080 \
  --mount type=volume,src=safari-community-data,dst=/data \
  safari-community:dev
```

In another terminal:

```sh
curl --fail http://127.0.0.1:8787/health
```

The image sets `BIND_HOST=0.0.0.0`, `PORT=8080` and `DATABASE_PATH=/data/community.sqlite`. `-e PORT=9090` overrides the port; adjust the container-side port mapping accordingly. `JAVA_OPTS` controls the launcher JVM; the image defaults to a 60% heap ceiling with exit on out-of-memory. The example supplies a 512 MiB container limit.

Keep the named volume when removing or replacing a container. Do not use a container's writable layer for durable SQLite data. Use one server instance per database volume. Bind-mounted data directories must be writable by UID 10001; a new named volume uses the image's prepared `/data` ownership. Backups and restore procedures remain necessary before a production rollout.

For a custom catalogue, additionally mount a readable JSON file read-only and set its path:

```sh
docker run --rm --name safari-community --memory=512m \
  -p 127.0.0.1:8787:8080 \
  --mount type=volume,src=safari-community-data,dst=/data \
  --mount type=bind,src=/absolute/path/park-catalogue.json,dst=/config/catalogue.json,readonly \
  -e CATALOGUE_PATH=/config/catalogue.json \
  safari-community:dev
```

The file must be readable by the non-root runtime. Catalogue validation still runs before startup. Restart the container to load a changed catalogue file.

Run the repeatable image smoke test after building:

```sh
bash server/scripts/docker-smoke.sh safari-community:dev
```

It uses its own temporary volume and container, checks non-root execution, HTTP health, duplicate retries, persistence across container replacement, a different `PORT`, a read-only catalogue override and unchanged-revision responses. Its isolated test resources are removed automatically; application data is untouched.

The Dockerfile supports selecting a target architecture through Docker Buildx. For an amd64 hosting target built on an ARM development machine, use `docker buildx build --platform linux/amd64 --load -f server/Dockerfile -t safari-community:dev .` and rerun the smoke test against that image. Native architecture is used by the normal build command.

This image prepares the service for hosting; it does not add authentication, TLS termination or production availability. The examples remain local-only. MapLibre tile hosting is deferred to the separate map workstream.

Docker validation checkpoint: the image was built and tested on `linux/arm64`. All 13 server tests passed with real HTTP tests enabled in the standalone JVM and main builds, and the Android debug build passed. The actual image smoke test passed non-root execution, persistent-volume recovery after container replacement, duplicate retries, an overridden port and a read-only catalogue mount. Temporary test containers and volumes were removed. The local image is tagged `safari-community:dev`; no image was pushed and no external deployment was performed.
