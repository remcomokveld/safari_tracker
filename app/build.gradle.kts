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
        manifestPlaceholders["developmentComponentsEnabled"] = "false"
        manifestPlaceholders["developmentToolExported"] = "false"
        manifestPlaceholders["communityNetworkSecurity"] = "@xml/community_network_security_strict"
        buildConfigField("String", "MAPTILER_API_KEY", "\"$maptilerKey\"")
        buildConfigField("String", "COMMUNITY_TESTER_TOKEN", "\"\"")
        buildConfigField("String", "COMMUNITY_ENDPOINT", "\"\"")
        ndk {
            // Reading through ProviderFactory makes the optional ABI a tracked configuration input.
            // No filter means every ABI available in our native dependencies is packaged.
            providers.gradleProperty("safari.abi").orNull?.let { abi ->
                require(abi in setOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")) {
                    "Unsupported safari.abi '$abi'. Use armeabi-v7a, arm64-v8a, x86 or x86_64; omit the property for all ABIs."
                }
                abiFilters += abi
            }
        }
    }
    buildFeatures.buildConfig = true
    buildFeatures.resValues = true
    buildTypes {
        debug {
            manifestPlaceholders["developmentComponentsEnabled"] = "true"
            manifestPlaceholders["developmentToolExported"] = "true"
            manifestPlaceholders["communityNetworkSecurity"] = "@xml/community_network_security"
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
            // The release default is empty. Only debug builds receive the supplied token.
            buildConfigField("String", "COMMUNITY_TESTER_TOKEN", "\"$token\"")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
}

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
    implementation(project(":features:safari"))
    implementation(project(":foundation:common"))
}
