# Build conventions

Module build scripts declare one convention plugin, dependencies and small pieces of
module identity. Shared build policy belongs here. This follows the approach in
Square's [Herding Elephants](https://developer.squareup.com/blog/herding-elephants/)
and [ADR 0019](../adrs/0019-shared-build-conventions.md).

| Convention | Role |
| --- | --- |
| `convention-root` | Root lifecycle and wrapper policy |
| `convention-formatting` | Repository-wide ktfmt formatting and checks |
| `convention-application` | Android application, SDK/compiler defaults, ABI selection, map key and release policy |
| `convention-module` | Android library defaults |
| `convention-development-tools` | Android development library and validated community connection inputs |
| `convention-multiplatform-jvm` | JVM multiplatform target, `jvmAndAndroidMain` source group and optional resources |
| `convention-multiplatform` | Adds Android and iOS targets and Metro |
| `convention-feature` | Multiplatform feature with Compose, Metro and Android host tests, plus optional database configuration |
| `convention-jvm` | Kotlin/JVM, serialization, Java 17 and JUnit Platform |
| `convention-jvm-application` | Adds application packaging to the JVM convention |

For example, the server declares its role and entry point, then its product
dependencies:

```kotlin
plugins { id("convention-jvm-application") }

application { mainClass.set("dev.mokveld.safari.server.CommunityServerKt") }

dependencies {
    implementation(project(":community"))
    // Server libraries belong here.
}
```

The `jvm` build-logic subproject contains conventions without Android plugin
dependencies. Both the normal build and `server-build` use these exact plugins;
the standalone server and Docker build need no Android SDK. The Android
conventions compose the JVM conventions through an implementation dependency.

Multiplatform modules can opt into Compose resources with
`multiplatformResources(packageName = "example.resources")`. The convention
applies the required plugins and dependencies and configures the generated
resource class package.

Configure each consuming project through its plugin. Avoid cross-project
configuration and `afterEvaluate`. Use Gradle providers for build inputs so
configuration-cache reuse tracks changes. Keep dependencies describing product
relationships in the module; centralize shared compiler, target, test and
packaging defaults here. Declare external plugin versions in the version
catalogue and add their implementations to the appropriate convention project.
Apply exactly one role plugin in each module. Compose additional plugins inside
the role and expose optional capabilities through metadata extensions. The
settings convention registers `checkModuleConvention` in every project using
Gradle's isolated lifecycle callback. It checks the project's build script if
present and is included in the module's `check` lifecycle.

Run the functional consumer tests with:

```sh
./gradlew -p build-logic test :jvm:test
```

They exercise ABI input changes and configuration-cache reuse, release policy,
development endpoint validation, Java bytecode level, JVM tests/application
packaging and shared multiplatform source compilation. Also validate actual app
and standalone server builds when changing their conventions.

Production code targets Java 17. Shared JVM and Android host tests run on Java 21
because their coroutine dependencies require it; the server application and its
tests use Java 17.

## Kotlin formatting

Run `./gradlew ktfmtFormat` to apply ktfmt's four-space Kotlin style, or
`./gradlew ktfmtCheck` to check it without changing files. The root `check`
lifecycle includes the formatting check. Run these commands from the repository
root: they cover Kotlin sources for every platform, tests and Kotlin Gradle
scripts, including `build-logic` and `server-build`. Build output and tool caches
are excluded. Keep formatter configuration in `convention-formatting`; modules
do not need to apply or configure it individually.

## Isolated Projects

The main and standalone server builds enable Gradle Isolated Projects in their
`gradle.properties` files. Verify the included build logic independently with
`./gradlew -p build-logic test :jvm:test --isolated-projects`. Project conventions
configure only their own project. Register build-wide callbacks from settings
with `gradle.lifecycle`.
