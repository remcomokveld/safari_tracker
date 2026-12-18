import java.util.Properties

plugins {
    alias(libs.plugins.conventionModule)
    alias(libs.plugins.sqldelight)
}

val maptilerLocalProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}
val maptilerKey = providers.environmentVariable("MAPTILER_API_KEY")
    .orElse(maptilerLocalProperties.getProperty("MAPTILER_API_KEY", "")).get().trim()
require(maptilerKey.matches(Regex("[A-Za-z0-9_-]*"))) { "MAPTILER_API_KEY contains unsupported characters" }

android {
    buildFeatures { buildConfig = true }
    defaultConfig { buildConfigField("String", "MAPTILER_API_KEY", "\"$maptilerKey\"") }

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
    implementation(libs.maplibre.compose)
    implementation(libs.maptiler.sdk)
    implementation(libs.play.services.location)
    implementation(libs.kotlinx.coroutines.play.services)
    testImplementation(libs.sqldelight.sqliteDriver)
    testImplementation(project(":foundation:common"))
    testImplementation("androidx.work:work-testing:2.12.0")
    testImplementation("androidx.room:room-runtime:2.8.4")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("junit:junit:4.13.2")
    testRuntimeOnly("org.junit.vintage:junit-vintage-engine")

}

sqldelight {
    databases {
        create("SafariDatabase") {
            packageName.set("dev.mokveld.safari.data.local")
            generateAsync = true
        }
    }
}
