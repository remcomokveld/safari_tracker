# Shared build conventions

Branch: `codex/build-conventions`, based on main `5136b48`.
Decision: [ADR 0019](../adrs/0019-shared-build-conventions.md).

Module build files now declare plugin roles, dependencies and small identity
metadata. The seven primary module scripts total 116 lines, down from 341.
Compiler/SDK/target setup, test defaults, build inputs, database generation and
packaging policy live in the included build. The root wrapper policy is also a
convention. [Build-logic documentation](../build-logic/README.md) describes the
roles and extension points.

The server uses `convention-jvm-application` in both normal and standalone builds.
JVM conventions live in the Android-independent `build-logic:jvm` project; Docker
includes only the convention sources it needs. Shared community sources use the
same source-set convention in both entry points.

Production bytecode remains Java 17. Shared JVM and Android host tests use a
Java 21 launcher because the coroutine dependency contains Java 21 bytecode.
Server production/tests remain on Java 17. TestKit checks both compiler output
and test runtime to preserve this distinction.

## Validation

- Functional TestKit tests cover ABI defaults and tracked overrides,
  configuration-cache reuse, release shrinking/network policy, endpoint
  validation, Java bytecode level, JVM tests/distributions and shared source sets.
- Standalone server tests and `installDist` pass with `ANDROID_HOME` and
  `ANDROID_SDK_ROOT` unset and HTTP tests enabled: 27 tests, no skips.
- Both app variants pass with explicit `-Psafari.abi=arm64-v8a`; their APKs contain
  only `lib/arm64-v8a` native libraries. Release lint-vital checks also pass.
- HTTP-enabled integration passes with no failures/skips: 134 Android feature
  host tests, seven feature JVM tests, three foundation JVM tests and 27 server
  tests (171 total).
- All four functional convention tests pass after the test-runtime correction.
- Repeating the actual combined app/test build reuses its configuration cache
  and succeeds in one second.
- The final Docker build passes: the clean Java 17 build stage runs server tests
  and `installDist`, then packages the non-root runtime image. No Android SDK or
  Android convention source is included in its build context.

No application behavior, storage schema or server API changes are intended.
