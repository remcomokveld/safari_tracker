pluginManagement {
    includeBuild("../build-logic/jvm")
    repositories {
        gradlePluginPortal {
            content {
                excludeGroup("org.jetbrains.kotlin")
            }
        }
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
    }
}

plugins {
    id("convention-jvm-settings")
}

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google.android")
                includeGroupAndSubgroups("com.google.testing.platform")
            }
        }
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
    }
    versionCatalogs { create("libs") { from(files("../gradle/libs.versions.toml")) } }
}

rootProject.name = "safari-server-build"

include(":community", ":server")

project(":community").projectDir = file("../community")

project(":community").buildFileName = "server-build.gradle.kts"

project(":server").projectDir = file("../server")
