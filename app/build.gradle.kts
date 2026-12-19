import java.net.URI

plugins {
    alias(libs.plugins.conventionAppliction)
}

android {
    namespace = "dev.mokveld.safari"
    defaultConfig {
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
            resValue("string", "community_base_url", endpoint)
            // Personal debug APK only. Release never receives this field or its value.
            buildConfigField("String", "COMMUNITY_TESTER_TOKEN", "\"$token\"")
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
    implementation(project(":features:safari"))
    implementation(project(":foundation:common"))
}
