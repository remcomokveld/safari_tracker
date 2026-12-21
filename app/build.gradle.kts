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
        manifestPlaceholders["communityNetworkSecurity"] = "@xml/community_network_security_strict"
        buildConfigField("String", "MAPTILER_API_KEY", "\"$maptilerKey\"")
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
            manifestPlaceholders["communityNetworkSecurity"] = "@xml/community_network_security"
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
    debugImplementation(project(":developer-tools"))
    implementation(project(":features:safari"))
    implementation(project(":foundation:common"))
}
