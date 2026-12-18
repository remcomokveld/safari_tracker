pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories { mavenCentral() }
    versionCatalogs { create("libs") { from(files("../gradle/libs.versions.toml")) } }
}

rootProject.name = "safari-server-build"
include(":community", ":server")
project(":community").projectDir = file("../community")
project(":server").projectDir = file("../server")
