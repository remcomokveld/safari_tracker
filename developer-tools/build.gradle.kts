plugins { id("convention-development-tools") }

android { namespace = "dev.mokveld.safari.developertools" }

kmpBuildConfig.packageName.set("dev.mokveld.safari.developertools")

kmpBuildConfig.put(
    "communityEndpoint",
    stringValue(
            "SAFARI_COMMUNITY_BASE_URL",
            defaultValue = "https://safari-community-testing.up.railway.app",
            secureUrl = true,
        )
        .trimEnd('/'),
)

kmpBuildConfig.put(
    "communityTesterToken",
    stringValue("SAFARI_COMMUNITY_TESTER_TOKEN", pattern = Regex("([A-Za-z0-9_-]{43,128})?")),
)

dependencies {
    implementation(project(":features:safari"))
    implementation(androidx.activity.activityCompose)
    implementation(androidx.lifecycle.lifecycleProcess)
    implementation(androidx.core.core)
    implementation(libs.maplibre.compose)
    implementation(libs.kotlinx.serializationJson)
}
