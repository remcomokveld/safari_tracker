import java.net.URI
import java.util.Properties

plugins {
    alias(libs.plugins.conventionAppliction)
}

val maptilerLocalProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}
val maptilerKey = providers.environmentVariable("MAPTILER_API_KEY")
    .orElse(maptilerLocalProperties.getProperty("MAPTILER_API_KEY", "")).get().trim()
require(maptilerKey.matches(Regex("[A-Za-z0-9_-]*"))) { "MAPTILER_API_KEY contains unsupported characters" }

android {
    namespace = "dev.mokveld.safari"
    defaultConfig {
        buildConfigField("String", "MAPTILER_API_KEY", "\"$maptilerKey\"")
        buildConfigField("String", "COMMUNITY_TESTER_TOKEN", "\"\"")
        buildConfigField("String", "COMMUNITY_ENDPOINT", "\"\"")
        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a")
        }
    }
    buildFeatures.buildConfig = true
    buildFeatures.resValues = true
    buildTypes {
        debug {
            val endpoint = providers.gradleProperty("SAFARI_COMMUNITY_BASE_URL")
                .orElse("https://safari-community-testing.up.railway.app").get().trim().trimEnd('/')
            val uri = URI(endpoint)
            require(uri.scheme == "https" || (uri.scheme == "http" && uri.host in listOf("localhost", "127.0.0.1", "10.0.2.2"))) {
                "Community endpoint requires HTTPS outside local development"
            }
            require(uri.host != null && uri.userInfo == null && uri.query == null && uri.fragment == null)
            val token = providers.gradleProperty("SAFARI_COMMUNITY_TESTER_TOKEN").orElse("").get().trim()
            require(token.isEmpty() || token.matches(Regex("[A-Za-z0-9_-]{43,128}"))) {
                "Invalid community tester token format"
            }
            buildConfigField("String", "COMMUNITY_ENDPOINT", "\"$endpoint\"")
            // Personal debug APK only. Release never receives this field or its value.
            buildConfigField("String", "COMMUNITY_TESTER_TOKEN", "\"$token\"")
        }
    }
}

dependencies {
    implementation(libs.dna.dispatchers)
    implementation(libs.androidx.core.splashscreen)
    implementation(androidx.work.workRuntime)
    implementation(libs.logcat)
    implementation(androidx.activity.activityCompose)
    implementation(androidx.startup.startupRuntime)
    implementation(androidx.fragment.fragmentKtx)
    implementation(androidx.composeMaterial3.material3)
    implementation(androidx.navigation3.navigation3Ui)
    implementation(androidx.lifecycle.lifecycleViewmodelNavigation3)
    debugImplementation(libs.maplibre.compose)
    debugImplementation(libs.kotlinx.serializationJson)
    implementation(project(":features:safari"))
    implementation(project(":foundation:common"))
}
