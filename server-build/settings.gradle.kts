pluginManagement {
    includeBuild("../build-logic")
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
    versionCatalogs { create("libs") { from(files("../gradle/libs.versions.toml")) } }
}

rootProject.name = "safari-server-build"

include(":community", ":server")

project(":community").projectDir = file("../community")

project(":community").buildFileName = "server-build.gradle.kts"

project(":server").projectDir = file("../server")
