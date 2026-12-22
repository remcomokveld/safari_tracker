# Continuous checks

`workflows/checks.yml` runs on pull requests targeting main, pushes to main, and
manual dispatch. New commits cancel older runs for the same PR or branch.

| Job | Checks |
| --- | --- |
| Formatting and build logic | Root `:check` (ktfmt) and convention-plugin TestKit tests |
| Android | Debug/release assembly, debug lint and Android host tests |
| Shared JVM tests | Safari and foundation tests, including loopback HTTP |
| Standalone server and container | Tests and distribution without Android SDK environment variables, plus the Docker build |
| iOS compilation (disabled) | No automatic job; compile device/simulator code locally |

The shared setup action installs Java 17 for compilation/server tests and the
full JetBrains Java 21 SDK matching the daemon criteria. It verifies `jlink` is
present. Android jobs accept SDK licenses; Gradle installs the platform/build
tools specified by the convention plugins. Gradle setup validates the wrapper
and uses Gradle's enhanced caching provider, with cache writes limited to main.
Enhanced caching provides fine-grained entries, deduplication and cleanup. It is
proprietary and currently free in preview for private repositories; see Gradle's
[distribution and licensing terms](https://github.com/gradle/actions/blob/main/DISTRIBUTION.md).

Checks use pinned action commits and read-only repository permissions. No app
or server credentials are needed. HTTP integration uses local test servers.
Reports are retained for seven days even when a job fails. APKs are not uploaded
as Actions artifacts; requested development deliveries follow the private
Google Drive workflow. CI assemblies select ARM64 to reduce build time; normal
builds continue to package all ABIs unless a property selects one.

Test and lint failures fail their job. The first run exposed test-fixture issues
with Android resources, dispatcher contexts, asynchronous assertions and the JVM
integration scope; fixes and verification are recorded in
[continuous checks](../work/continuous-checks.md). Gradle's `--continue` lets
independent tasks finish so reports show more than the first failure. iOS checks
compile shared Kotlin, without claiming an iOS app or UI test.

Branch protection is configured separately in GitHub settings. This workflow
does not change deployment settings or deploy either application.

The iOS job is explicitly disabled at the user's request. Automatic CI currently
runs only on Linux; iOS device/simulator compilation remains available locally.
