# 0018: Incremental multiplatform adoption

- Date: 2026-12-21
- Status: Accepted
- Implementation: Safari uses Compose Multiplatform with Android as its only target. JVM and iOS targets remain future steps.

## Context

The app needs a path to iOS and desktop integration tests. The Android library currently relies on build variants for configuration and development behavior.

## Decision

Convert the Safari feature to Kotlin Multiplatform with Android as its only target first. Keep the Android application as the entry point. Supply variant configuration and development behavior through interfaces provided by the application Metro graph. Keep Android application code in the main source set. Include the developer tools library in debug builds. It contributes optional bindings to the application graph and owns its Android manifest and resources. The graph uses the absence of these bindings for release behavior.

Adopt Compose Multiplatform with Android as the only target. While Android is the sole target, keep feature Kotlin sources in `commonMain`, including code that currently uses Android APIs. Move platform specific code into the appropriate source sets as additional targets are introduced. Add JVM and iOS targets in separate steps. Keep the existing Gradle module boundaries during this work.

## Consequences

The Android KMP library has one variant. Android manifests, Android resources and assets remain in the Android source set. Compose resources and SQLDelight schemas live in the common source set. Some Kotlin code in `commonMain` still uses Android APIs and will need to move when another target is added. Host tests remain Android host tests until the JVM target is introduced.

## Open questions

The platform implementations for iOS and the extent of shared UI will be addressed in subsequent steps.
