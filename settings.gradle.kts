pluginManagement {
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
    }
    includeBuild("./build-logic")
}

plugins {
    id("convention-settings")
}

include(":app")

modules {
    foundation("common", includeContract = true)
    feature("safari")
}
