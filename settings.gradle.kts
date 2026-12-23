pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google.android")
                includeGroupAndSubgroups("com.google.testing.platform")
            }
        }
        gradlePluginPortal {
            content {
                excludeGroup("org.jetbrains.kotlin")
            }
        }
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
    }
    includeBuild("./build-logic")
}

plugins {
    id("convention-settings")
}

include(":app", ":community", ":server", ":developer-tools")

modules {
    foundation("common", includeContract = true)
    feature("safari")
}

storageSchemas.application(":app")
