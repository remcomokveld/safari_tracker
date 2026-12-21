# 0018: Incremental multiplatform adoption

- Date: 2026-12-21
- Status: Accepted
- Implementation: Safari feature uses the Android KMP library plugin. Compose Multiplatform, JVM and iOS targets remain future steps.

## Context

The app needs a path to iOS and desktop integration tests. The Android library currently relies on build variants for configuration and development behavior.

## Decision

Convert the Safari feature to Kotlin Multiplatform with Android as its only target first. Keep the Android application as the entry point. Supply variant configuration and development behavior through interfaces provided by the application Metro graph. Keep Android application code in the main source set. Include the developer tools library in debug builds. It contributes optional bindings to the application graph and owns its Android manifest and resources. The graph uses the absence of these bindings for release behavior.

Adopt Compose Multiplatform next, then add JVM and iOS targets as separate steps. Keep the existing Gradle module boundaries during this work.

## Consequences

The Android KMP library has one variant. Android resources remain in the Android source set. SQLDelight schema and the models referenced by generated code live in the common source set. Host tests remain Android host tests until the JVM target is introduced.

## Open questions

The platform implementations for iOS and the extent of shared UI will be addressed in subsequent steps.
