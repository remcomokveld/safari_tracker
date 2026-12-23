# 0019: Shared build conventions and declarative modules

- Status: Accepted
- Implementation: Implemented. App and server builds, 171 integration tests and four functional convention tests pass; real-build configuration-cache reuse is verified. See [validation notes](../work/build-conventions.md).

## Context

The user wants module build files to be almost empty, following the model described in Square's [Herding Elephants](https://developer.squareup.com/blog/herding-elephants/). Recent multiplatform changes moved target setup, compiler flags, test configuration and property handling back into individual modules. The server must follow the same build standards as Android.

## Decision

Keep build policy in the included build-logic build. Module scripts declare their role through convention plugins, their dependencies and small module-specific metadata such as namespace, application entry point or database name/package. Do not put conditional property handling, target creation, toolchain/test defaults or task configuration in module scripts.

Each module applies exactly one convention plugin. Role plugins compose other
plugins internally and expose optional capabilities through metadata extensions.
Modules do not apply additional convention or external plugins directly. A
settings convention registers a check in every project through Gradle's state
isolating lifecycle callback. The check uses the project's build script when
present and runs with the module's `check` task in both builds. Projects without
a build script are valid, including implicit parent projects.

Provide composed conventions for the Android app and developer-tools library, Android/JVM multiplatform libraries and features, database generation, and JVM applications. Features opt into shared Compose and host-test defaults. The database convention owns asynchronous generation; the feature declares its schema identity. Dependency declarations remain visible in modules rather than moving product relationships into build logic.

Keep JVM conventions in a build-logic subproject without Android plugin dependencies. The normal build and standalone server build resolve the same JVM application convention. The standalone community build selects the JVM-only multiplatform convention and the same shared source directory. Android tooling is not required to build/package the server. Docker includes the necessary convention sources and both community entry-point scripts.

Read version catalogues from each consuming project. Apply conventions locally through plugins, without allprojects/subprojects configuration or afterEvaluate hooks. Enable Gradle Isolated Projects in the main and standalone server builds. CI also checks the build logic with Isolated Projects enabled. Read ABI, endpoint, token and map-key inputs through Gradle providers; preserve tracked ABI selection, secure endpoint validation, debug-only credentials, release shrinking and existing toolchain/platform versions.

Generate Android build configuration values as Kotlin sources with the shared convention. Android BuildConfig generation stays disabled.

## Validation

Repository formatting is also shared build policy: the root formatting convention
uses ktfmt's four-space Kotlin style for Kotlin sources and scripts, including
included builds. `ktfmtFormat` applies it, `ktfmtCheck` verifies it, and root
`check` includes verification. Generated output and tool caches are excluded.

Use functional Gradle TestKit consumers to verify configuration-cache reuse/input invalidation, ABI defaults/overrides, release policy, secure development endpoints, JVM compiler/test/package behavior and shared source-set compilation. Validate the actual application and server builds as integration checks, including a standalone server build without Android SDK environment variables. Record any baseline lint/test failures separately from regressions introduced by the refactor.
