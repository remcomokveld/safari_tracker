import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("convention-multiplatform-jvm")
    id("com.android.kotlin.multiplatform.library")
}

kotlin {
    iosArm64()
    iosSimulatorArm64()
    android {
        namespace =
            "dev.mokveld" +
                project.path.trim(':').replace(':', '.').replace('-', '.').let {
                    if (it.isEmpty()) "" else ".$it"
                }
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = 26
        androidResources.enable = true
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    sourceSets {
        androidMain.get().dependsOn(getByName("jvmAndAndroidMain"))
        val iosMain = maybeCreate("iosMain")
        iosMain.dependsOn(commonMain.get())
        getByName("iosArm64Main").dependsOn(iosMain)
        getByName("iosSimulatorArm64Main").dependsOn(iosMain)
    }
}

registerModuleConventionCheck()
