plugins { id("convention-development-tools") }

android { namespace = "dev.mokveld.safari.developertools" }

buildConfiguration {
    packageName.set("dev.mokveld.safari.developertools")
    communityEndpoint()
    communityTesterToken()
}

dependencies {
    implementation(project(":features:safari"))
    implementation(androidx.activity.activityCompose)
    implementation(androidx.lifecycle.lifecycleProcess)
    implementation(androidx.core.core)
    implementation(libs.maplibre.compose)
    implementation(libs.kotlinx.serializationJson)
}
