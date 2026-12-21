# 0018: Incremental multiplatform adoption

- Date: 2026-12-21
- Status: Accepted
- Implementation: Safari uses Compose Multiplatform with Android and JVM targets. iOS remains a future step.

## Context

The app needs a path to iOS and desktop integration tests. The Android library currently relies on build variants for configuration and development behavior.

## Decision

Convert the Safari feature to Kotlin Multiplatform with Android as its only target first. Keep the Android application as the entry point. Supply variant configuration and development behavior through interfaces provided by the application Metro graph. Keep Android application code in the main source set. Include the developer tools library in debug builds. It contributes optional bindings to the application graph and owns its Android manifest and resources. The graph uses the absence of these bindings for release behavior.

Adopt Compose Multiplatform with Android as the only target. Keep existing sources in their current source sets until sharing code or adding another target requires a move. Add JVM and iOS targets in separate steps. Share the database, catalogue and sync logic between Android and JVM in a source set for both targets. Keep platform services and UI in Android until they need another target. Keep the existing Gradle module boundaries during this work.

## Consequences

The Android KMP library has one variant. Android UI, manifests, resources and assets remain in the Android source set. Compose dependencies are available in `commonMain` for shared UI as targets are added. SQLDelight schemas and their models live in the common source set. Run the portable integration cases with `./gradlew :features:safari:jvmTest`. Set `COMMUNITY_HTTP_TEST=1` to include the two-client loopback HTTP case. Android-specific host tests remain on the Android target. The common contract supports both targets; Android implementations and their test fixtures remain in the Android library.

## Open questions

The platform implementations for iOS and the extent of shared UI will be addressed in subsequent steps.
