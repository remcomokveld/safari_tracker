plugins {
    alias(libs.plugins.conventionModule)
    alias(libs.plugins.sqldelight)
}

android {
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

contractDependencies {
    foundation("common")
}

dependencies {
    implementation(project(":community"))
    testImplementation(project(":server"))
    implementation(androidx.work.workRuntime)
    implementation(androidx.activity.activityCompose)
    implementation(androidx.lifecycle.lifecycleProcess)
    implementation(androidx.lifecycle.lifecycleService)
    implementation(androidx.core.core)
    implementation(libs.logcat)
    implementation(androidx.composeMaterial.materialIconsExtended)
    implementation(libs.mapbox.android)
    implementation(libs.mapbox.compose)
    implementation(libs.play.services.location)
    implementation(libs.kotlinx.coroutines.play.services)
    testImplementation(libs.sqldelight.sqliteDriver)
    testImplementation(project(":foundation:common"))

}

sqldelight {
    databases {
        create("SafariDatabase") {
            packageName.set("dev.mokveld.safari.data.local")
            generateAsync = true
        }
    }
}
