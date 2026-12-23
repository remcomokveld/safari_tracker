# Project workflow

- Use strong time types: `kotlin.time.Instant` for timestamps and `kotlin.time.Duration` for durations. Serialize timestamps as ISO 8601 strings in HTTP and SQLite; avoid epoch-millisecond fields. Convert durations to raw units only at platform API boundaries.
- Use Ktor for HTTP clients and servers.
- Write project code in Kotlin, including generated sources and build logic. Do not add Java source files.
- Use imports for Kotlin types, annotations and functions rather than fully qualified names in code. When names conflict, use a clear, descriptive import alias such as `JavaInstant` or `runCoroutineTest`.
- Keep module build scripts declarative and apply exactly one convention plugin per module. Compose other plugins inside that role and expose optional behavior through small metadata extensions. Put target/toolchain/test defaults, build-property handling and task policy in shared build-logic conventions, including the server and standalone server build. Avoid cross-project configuration.
- Format Kotlin sources and Kotlin Gradle scripts with `./gradlew ktfmtFormat` from the repository root. Verify with `./gradlew ktfmtCheck`; root `check` also includes this check. Use the shared four-space Kotlin style rather than module-specific formatter configuration.
- Use Jetpack DataStore exclusively for app-owned non-database persisted state. Reuse the typed DataStoreProvider for ordinary state; keep credentials encrypted with an Android Keystore-backed DataStore serializer. Do not introduce SharedPreferences or custom state files. Map/media content files and SDK-managed caches/databases retain their appropriate storage.
- Package all available native ABIs by default. Select a single ABI through the tracked Gradle property `-Psafari.abi=<abi>` when needed. For every requested APK upload, explicitly build with `-Psafari.abi=arm64-v8a` (Pixel 8) and verify that the APK contains only `lib/arm64-v8a` native libraries. Do not rely on an environment variable or a previous build's ABI selection.
- Deliver installable development builds through a Google Drive file link. Upload the verified Pixel 8 (`arm64-v8a`)-only APK to the user's Drive and return the actual uploaded file URL. A local APK file is an intermediate artifact, not the final delivery. Keep sharing private unless the user explicitly requests broader access. Google Play publishing is not part of this workflow.

- Read `adrs/README.md` before consequential product or architecture changes. Record agreed decisions in `adrs/` and keep implementation status current.
- Make small, coherent Git commits at validated checkpoints during ongoing work. Do not leave an entire work session uncommitted.
- Keep pull requests focused on their stated purpose. When feedback identifies an unrelated issue already on `main`, open a separate PR from `main` to fix it first, then resume the original work.
- Treat process death during a drive as normal. Persist recorded data and unfinished sighting input in durable storage; activity configuration handling and Compose memory are not persistence mechanisms.
- Verify recovery by reopening storage and testing interrupted/retried operations. Keep demo data isolated from real sightings.
- Until the user revokes this permission, all server data and Safari Tracker app data on phones/emulators may be wiped, or an app-data wipe required for a development build, when it simplifies development or testing. Normal app persistence and process-death recovery remain product requirements; an intentional reset is not evidence that recovery works.
- During early development, maintain only the current database schema. Do not add schema migrations, legacy data backfills or compatibility tests. Incompatible upgrades may fail and require clearing app data. Revisit upgrade compatibility only when the user requests it.
- Read `WORKSTREAMS.md` for active feature ownership and integration agreements when coordinating work across chats.

<!-- CODEGRAPH_START -->
## CodeGraph

In repositories indexed by CodeGraph (a `.codegraph/` directory exists at the repo root), reach for it BEFORE grep/find or reading files when you need to understand or locate code:

- **MCP tool** (when available): `codegraph_explore` answers most code questions in one call — the relevant symbols' verbatim source plus the call paths between them, including dynamic-dispatch hops grep can't follow. Name a file or symbol in the query to read its current line-numbered source. If it's listed but deferred, load it by name via tool search.
- **Shell** (always works): `codegraph explore "<symbol names or question>"` prints the same output.

If there is no `.codegraph/` directory, skip CodeGraph entirely — indexing is the user's decision.
<!-- CODEGRAPH_END -->
