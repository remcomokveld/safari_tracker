plugins { id("convention-development-tools") }

android { namespace = "dev.mokveld.safari.developertools" }

dependencies {
    implementation(project(":features:safari"))
    implementation(androidx.activity.activityCompose)
    implementation(androidx.lifecycle.lifecycleProcess)
    implementation(androidx.core.core)
    implementation(libs.maplibre.compose)
    implementation(libs.kotlinx.serializationJson)
}
