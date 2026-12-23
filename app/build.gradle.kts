plugins { id("convention-application") }

android {
    namespace = "dev.mokveld.safari"
    defaultConfig {
        manifestPlaceholders["communityNetworkSecurity"] = "@xml/community_network_security_strict"
    }
    buildTypes {
        debug {
            manifestPlaceholders["communityNetworkSecurity"] = "@xml/community_network_security"
        }
    }
}

kmpBuildConfig.packageName.set("dev.mokveld.safari")

kmpBuildConfig.put(
    "mapTilerKey",
    stringValue("MAPTILER_API_KEY", pattern = Regex("[A-Za-z0-9_-]*")),
)

dependencies {
    implementation(libs.dna.dispatchers)
    implementation(libs.androidx.core.splashscreen)
    implementation(androidx.work.workRuntime)
    implementation(androidx.lifecycle.lifecycleProcess)
    implementation(libs.logcat)
    implementation(androidx.activity.activityCompose)
    implementation(androidx.startup.startupRuntime)
    implementation(androidx.fragment.fragmentKtx)
    implementation(androidx.composeMaterial3.material3)
    implementation(androidx.navigation3.navigation3Ui)
    implementation(androidx.lifecycle.lifecycleViewmodelNavigation3)
    implementation(libs.maplibre.compose)
    implementation(libs.kotlinx.serializationJson)
    debugImplementation(project(":developer-tools"))
    implementation(project(":features:safari"))
    implementation(project(":foundation:common"))
}
