import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    jvmToolchain(17)
    jvm { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
    compilerOptions {
        optIn.add("kotlinx.coroutines.ExperimentalCoroutinesApi")
        optIn.add("kotlinx.serialization.ExperimentalSerializationApi")
    }
    sourceSets {
        val jvmAndAndroidMain =
            create("jvmAndAndroidMain") {
                dependsOn(commonMain.get())
            }
        jvmMain.get().dependsOn(jvmAndAndroidMain)
    }
}

// Shared JVM dependencies include Java 21 bytecode; production code still targets Java 17.
configureJvmTests("jvmTest", runtimeVersion = 21)

registerModuleConventionCheck()
