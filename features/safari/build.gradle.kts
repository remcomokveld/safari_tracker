import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    alias(libs.plugins.composeMultiplatform)
    id("org.jetbrains.kotlin.plugin.compose")
    kotlin("plugin.power-assert")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("dev.zacsweers.metro")
    alias(libs.plugins.sqldelight)
}

kotlin {
    android {
        namespace = "dev.mokveld.features.safari"
        compileSdk {
            version = release(37) { minorApiLevel = 2 }
        }
        minSdk = 26
        androidResources.enable = true
        withHostTest { isIncludeAndroidResources = true }
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    jvm { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

    compilerOptions {
        optIn.add("kotlinx.coroutines.ExperimentalCoroutinesApi")
        optIn.add("kotlinx.serialization.ExperimentalSerializationApi")
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.material3)
        }
        val jvmAndAndroidMain = create("jvmAndAndroidMain") {
            dependsOn(commonMain.get())
            dependencies {
                api(project(":foundation:common-contract"))
                implementation(project(":community"))
                implementation(libs.kotlinx.serializationJson)
                implementation(libs.dna.dispatchers)
            }
        }
        getByName("androidMain").dependsOn(jvmAndAndroidMain)
        getByName("jvmMain").dependsOn(jvmAndAndroidMain)
        androidMain.dependencies {
            implementation(project.dependencies.platform(androidXLibrary("compose-composeBom")))
            implementation(androidXLibrary("composeUi-uiToolingPreview"))
            implementation(androidXLibrary("composeMaterial-materialIconsExtended"))
            implementation(libs.kotlinx.serializationJson)
            implementation(libs.dna.dispatchers)
            implementation(androidx.work.workRuntime)
            implementation(androidx.activity.activityCompose)
            implementation(androidx.lifecycle.lifecycleProcess)
            implementation(androidx.lifecycle.lifecycleService)
            implementation(androidx.core.core)
            implementation(libs.logcat)
            implementation(libs.maplibre.compose)
            implementation(libs.maptiler.sdk)
            implementation(libs.play.services.location)
            implementation(libs.kotlinx.coroutines.play.services)
        }
        jvmTest.dependencies {
            implementation(project(":server"))
            implementation(libs.sqldelight.sqliteDriver)
            implementation(libs.kotlinx.coroutineTest)
            implementation(project.dependencies.platform(libs.junit.bom))
            implementation(libs.junit.jupiter)
            runtimeOnly(libs.junit.launcher)
        }
        getByName("androidHostTest").dependencies {
            implementation(project(":server"))
            implementation(project(":foundation:common"))
            implementation(project.dependencies.testFixtures(project(":foundation:common")))
            implementation(libs.sqldelight.sqliteDriver)
            implementation(libs.dna.dispatchersTest)
            implementation(libs.kotlinx.coroutineTest)
            implementation(project.dependencies.platform(libs.junit.bom))
            implementation(libs.junit.jupiter)
            implementation("androidx.work:work-testing:2.12.0")
            implementation("androidx.room:room-runtime:2.8.4")
            implementation("org.robolectric:robolectric:4.18.1")
            implementation("junit:junit:4.13.2")
            runtimeOnly(libs.junit.launcher)
            runtimeOnly("org.junit.vintage:junit-vintage-engine")
        }
    }
}

composeCompiler {
    stabilityConfigurationFiles.add(rootProject.layout.projectDirectory.file("stability_config.conf"))
}

tasks.withType<Test>().configureEach { useJUnitPlatform() }

sqldelight {
    databases {
        create("SafariDatabase") {
            packageName.set("dev.mokveld.safari.data.local")
            generateAsync = true
        }
    }
}
