# 0018: Incremental multiplatform adoption

- Date: 2026-12-21
- Status: Accepted
- Implementation: Safari uses Compose Multiplatform with Android and JVM targets. iOS remains a future step. The community module supports Android and JVM. The foundation contract and implementation support Android and JVM.

## Context

The app needs a path to iOS and desktop integration tests. The Android library currently relies on build variants for configuration and development behavior.

## Decision

Convert the Safari feature to Kotlin Multiplatform with Android as its only target first. Keep the Android application as the entry point. Supply variant configuration and development behavior through interfaces provided by the application Metro graph. Keep Android application code in the main source set. Include the developer tools library in debug builds. It contributes optional bindings to the application graph and owns its Android manifest and resources. The graph uses the absence of these bindings for release behavior.

Adopt Compose Multiplatform with Android as the only target. Keep existing sources in their current source sets until sharing code or adding another target requires a move. Add JVM and iOS targets to Safari in separate steps. Share database, catalogue and sync logic between Android and JVM. The shared Sighting model lives in common code alongside the other portable models. Keep the existing Gradle module boundaries during this work.

## Consequences

The Android KMP library has one variant. Android UI, manifests, resources and assets remain in the Android source set. Compose dependencies are available in `commonMain` for shared UI as targets are added. SQLDelight schemas and their models live in the common source set. Host tests remain Android host tests until the JVM target is introduced.

The community module parses HTTP dates in common code with kotlinx-datetime. HTTP engine selection and bundled catalogue loading remain in its Android and JVM source set. The foundation implementation shares its DataStore provider and network executor. Platform source sets provide storage locations, SQL drivers, resources and HTTP clients through Metro. The standalone server build continues to use the JVM target without Android tooling.

## Open questions

The platform implementations for iOS and the extent of shared UI will be addressed in subsequent steps.
