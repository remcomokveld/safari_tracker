import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
    kotlin("plugin.power-assert")

    id("org.jetbrains.kotlin.plugin.serialization")
    id("dev.zacsweers.metro")
}

android {
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    namespace = "dev.mokveld.${path.replace("-", ":").split(":").filter { it.isNotEmpty() }.joinToString(".")}"
    defaultConfig {
        minSdk = 26
    }
    buildFeatures {
        compose = true
        testFixtures.enable = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    testOptions { unitTests { isIncludeAndroidResources = true } }
}

composeCompiler {
    stabilityConfigurationFiles.add(rootProject.layout.projectDirectory.file("stability_config.conf"))
}

extensions.create<ContractDependenciesExtension>("contractDependencies")

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
        optIn.add("kotlinx.coroutines.ExperimentalCoroutinesApi")
        optIn.add("kotlinx.serialization.ExperimentalSerializationApi")
    }
}

tasks.withType<Test> { useJUnitPlatform() }

dependencies {
    implementation(platform(androidXLibrary("compose-composeBom")))

    implementation(androidXLibrary("composeRuntime-runtime"))
    testFixturesImplementation(androidXLibrary("composeRuntime-runtime"))

    implementation(androidXLibrary("composeUi-ui"))
    implementation(androidXLibrary("composeUi-uiToolingPreview"))
    debugImplementation(androidXLibrary("composeUi-uiTooling"))

    implementation(androidXLibrary("composeMaterial-materialIconsExtended"))
    implementation(androidXLibrary("composeMaterial3-material3"))

    implementation(catalogLibrary("kotlinx-serializationJson"))
    testFixturesImplementation(catalogLibrary("kotlinx-serializationJson"))

    coreLibraryDesugaring(catalogLibrary("android-desugar"))

    implementation(catalogLibrary("dna-dispatchers"))
    testImplementation(catalogLibrary("dna-dispatchersTest"))

    testFixturesImplementation(kotlin("stdlib"))

    testFixturesImplementation(catalogLibrary("kotlinx-coroutineTest"))
    testImplementation(catalogLibrary("kotlinx-coroutineTest"))

    testImplementation(platform(catalogLibrary("junit-bom")))
    testImplementation(catalogLibrary("junit-jupiter"))
    testRuntimeOnly(catalogLibrary("junit-launcher"))
}
