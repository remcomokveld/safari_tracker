import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// The standalone server build does not require the Android SDK or Android Gradle plugin.
kotlin {
    jvm { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.serializationJson)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.contentNegotiation)
            implementation(libs.ktor.serialization.json)
        }
        jvmMain {
            kotlin.srcDir("src/jvmAndAndroidMain/kotlin")
            resources.srcDir("src/jvmAndAndroidMain/resources")
            dependencies { implementation(libs.ktor.client.okhttp) }
        }
    }
}
