import java.net.URI

plugins {
    alias(libs.plugins.conventionModule)
}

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

android {
    namespace = "dev.mokveld.safari.developertools"
    buildFeatures.buildConfig = true
    defaultConfig {
        buildConfigField("String", "COMMUNITY_ENDPOINT", "\"$endpoint\"")
        buildConfigField("String", "COMMUNITY_TESTER_TOKEN", "\"$token\"")
    }
}

dependencies {
    implementation(project(":features:safari"))
    implementation(androidx.activity.activityCompose)
    implementation(androidx.lifecycle.lifecycleProcess)
    implementation(androidx.core.core)
    implementation(libs.maplibre.compose)
    implementation(libs.kotlinx.serializationJson)
}
