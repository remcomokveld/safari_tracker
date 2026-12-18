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

include(":app", ":community", ":server")

modules {
    foundation("common", includeContract = true)
    feature("safari")
}
