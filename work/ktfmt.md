# Consistent Kotlin formatting

Branch: `codex/ktfmt`, based on main `836f0db` (including the iOS targets).

The root convention applies `convention-formatting`, using the existing pinned
ktfmt Gradle plugin 0.29.0 and four-space Kotlin style. Root `ktfmtFormat` and
`ktfmtCheck` cover Kotlin sources/tests for Android, JVM and iOS, plus Kotlin
scripts in the main and included builds. Root `check` includes verification.
Module build files need no additional configuration; generated build output and
tool caches are excluded.

Setup and the mechanical formatting pass are separate commits. The latter
formats 199 files; one inline comment was moved above its expression so wrapped
comment indentation stays stable.

## Validation

- The initial check rejected the existing inconsistent formatting.
- After formatting, root `:check` passes and reuses the configuration cache.
- The Android debug APK assembles with explicit `-Psafari.abi=arm64-v8a`.
- Four convention-plugin functional tests pass. Three foundation JVM tests and
  27 server tests pass. All seven feature JVM tests pass with HTTP enabled on an
  independent rerun; the initial combined run hit coroutine timeouts in two tests.
  The two-client HTTP timeout also reproduces in the full JVM suite on clean main.
- Android host tests report 31 failures out of 134. Running the same suite on
  clean main `836f0db` produces the identical 31 failed test names and exception
  types. Compose resource loading without registered instrumentation accounts
  for most failures; these are baseline failures, not formatting fixes.
- An additional combined app/check invocation hits an existing local JDK issue:
  the daemon criteria select a JetBrains Java 21 installation without `jlink`,
  causing Android's JDK image transform to fail while caching that task graph.
  Root formatting verification and its configuration-cache reuse pass. No JDK
  policy or local JDK installation is changed by this formatting task.

No runtime behavior or storage schema changes are intended.

## Imports

Kotlin references use imports throughout app, shared, platform and test code.
Conflicting names use descriptive aliases, including `JavaInstant` and
`runCoroutineTest`. Generated TestKit source examples also use imports. The
contributor instructions record this rule for future work.

Android app compilation, Android host-test compilation, JVM test compilation,
server tests and root formatting verification pass after this cleanup. To bypass
the incomplete local JetBrains JDK for this check, validation temporarily used
the complete cached JDK 25; the tracked daemon criteria were restored afterward,
and production Java 17 compilation targets were preserved.

The two JVM convention fixture tests also pass with their new imports. The
HTTP-enabled feature JVM rerun reproduced the previously documented two-client
coroutine timeout and was stopped after that failure; this rerun is not a passing
suite result.
