plugins { id("convention-development-tools") }

android { namespace = "dev.mokveld.safari.developertools" }

kmpBuildConfig.packageName.set("dev.mokveld.safari.developertools")

kmpBuildConfig.put("communityEndpoint", stringValue("SAFARI_COMMUNITY_BASE_URL"))

kmpBuildConfig.put("communityTesterToken", stringValue("SAFARI_COMMUNITY_TESTER_TOKEN"))

dependencies {
    implementation(project(":features:safari"))
    implementation(androidx.activity.activityCompose)
    implementation(androidx.lifecycle.lifecycleProcess)
    implementation(androidx.core.core)
    implementation(libs.maplibre.compose)
    implementation(libs.kotlinx.serializationJson)
}
