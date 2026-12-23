import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.attributes.Usage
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
    getByName("release") {
        isMinifyEnabled = true
        isShrinkResources = true
        proguardFiles(android.getDefaultProguardFile("proguard-android-optimize.txt"))
    }
}

configureKotlinBuildConfiguration()

val storageSchemaManifest = registerStorageSchemaManifest()

val buildConfiguration =
    tasks.named<GenerateKotlinBuildConfiguration>("generateKotlinBuildConfiguration")

androidComponents.onVariants { variant ->
    val dependencySchemas =
        variant.runtimeConfiguration.incoming
            .artifactView {
                withVariantReselection()
                attributes.attribute(
                    Usage.USAGE_ATTRIBUTE,
                    objects.named(Usage::class.java, STORAGE_SCHEMA_USAGE),
                )
                componentFilter { it is ProjectComponentIdentifier }
            }
            .files
    val storageSchemaHash =
        tasks.register<GenerateStorageSchemaHash>(
            variant.computeTaskName("generate", "StorageSchemaHash"),
        ) {
            schemas.from(storageSchemaManifest.flatMap { it.outputFile }, dependencySchemas)
            packageName.set("dev.mokveld.safari.storage")
            outputDirectory.set(
                layout.buildDirectory.dir("generated/storage-schema/${variant.name}/kotlin"),
            )
        }
    variant.sources.kotlin?.addGeneratedSourceDirectory(storageSchemaHash) { it.outputDirectory }
    variant.sources.kotlin?.addGeneratedSourceDirectory(buildConfiguration) { it.outputDirectory }
}
