import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("dev.zacsweers.metro")
}

kotlin {
    android {
        namespace = "dev.mokveld.foundation.common.contract"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = 26
        androidResources.enable = true
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    jvm { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
    sourceSets {
        commonMain.dependencies {
            api(androidx.datastore.datastorePreferences)
            api(libs.sqldelight.runtime)
            api(libs.sqldelight.coroutines)
            api(libs.sqldelight.async)
            api(libs.kotlinx.serializationJson)
        }
    }
}
