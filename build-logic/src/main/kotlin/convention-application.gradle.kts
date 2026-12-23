import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("dev.zacsweers.metro")
}

android {
    compileSdk {
        version =
            release(37) {
                minorApiLevel = 2
            }
    }
    defaultConfig {
        minSdk = 26
        targetSdk = 37
        manifestPlaceholders["communityNetworkSecurity"] = "@xml/community_network_security_strict"
        project.selectedAbi()?.let { ndk.abiFilters += it }
    }
    buildFeatures {
        compose = true
        buildConfig = false
        resValues = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    implementation(platform(androidXLibrary("compose-composeBom")))
    coreLibraryDesugaring(catalogLibrary("android-desugar"))
}

android.buildTypes {
    getByName("debug") {
        manifestPlaceholders["communityNetworkSecurity"] = "@xml/community_network_security"
    }
    getByName("release") {
        isMinifyEnabled = true
        isShrinkResources = true
        proguardFiles(android.getDefaultProguardFile("proguard-android-optimize.txt"))
    }
}

val buildConfiguration =
    generateKotlinBuildConfiguration(
        "dev.mokveld.safari",
        mapOf("mapTilerKey" to project.mapTilerKey()),
    )

androidComponents.onVariants { variant ->
    variant.sources.kotlin?.addGeneratedSourceDirectory(buildConfiguration) { it.outputDirectory }
}
