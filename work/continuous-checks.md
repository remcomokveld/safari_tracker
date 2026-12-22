# Continuous checks

Branch: `codex/github-actions`, PR #21, based on main `ff56918`.

The workflow runs independent formatting/build-logic, Android, shared JVM,
standalone server/container and iOS compilation jobs. Actions are commit-pinned,
repository access is read-only, reports survive failures and older runs are
cancelled. See [.github/README.md](../.github/README.md) for commands and scope.

## First run and corrections

The corrected setup installs a full JetBrains Java 21 SDK matching the daemon
criteria and explicitly requests the supported Android `platform-tools` package.
The first complete hosted run passed formatting/convention tests, standalone
server/container packaging and iOS compilation. It exposed two failing jobs:

- Android: 31 host-test failures and 26 dispatcher-context lint errors.
- Shared JVM: the two-client and drive-recovery cases timed out intermittently.

Android host tests now preload the real merged catalogue asset through a JUnit
extension. The catalogue loader accepts a resource-reader callback while its
default continues to use the packaged Compose resource. This avoids requiring
instrumentation in plain JVM tests and still validates the merged Android asset.
Coroutine unit tests use the existing dispatcher-aware test helper. State
assertions await published database values rather than assuming that advancing
virtual time finishes real database I/O.

The JDBC/HTTP integration harness now uses real dispatchers with an explicit
application scope, a 30-second real-time bound and cancellation/join cleanup.
These cases exercise real storage, network and reopen behavior; virtual-time unit
tests retain their existing scheduler. No tests or lint rules are suppressed and
no schema, migration or app persistence behavior changes are made.

## Local validation

- All 134 Android host tests pass with HTTP enabled and no skips.
- Android debug lint passes.
- All seven feature JVM tests pass with HTTP enabled, including four consecutive
  complete suite runs after the integration harness change.
- Final ktfmt verification passes.

Android checks used the complete cached JDK 25 to bypass the incomplete local
JetBrains runtime; tracked daemon criteria were restored. CI uses the full Java
21 SDK. Temporary diagnostic checkpoints and shorter diagnostic timeouts were
removed before committing.

The updated hosted run remains the final cross-platform verification.
