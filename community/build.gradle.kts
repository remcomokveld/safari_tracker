plugins {
    id("convention-multiplatform")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

kotlin { android { namespace = "dev.mokveld.safari.community" } }

dependencies {
    commonMainImplementation(libs.compose.runtime)
    commonMainImplementation(libs.compose.resources)
    commonMainImplementation(libs.kotlinx.datetime)
    commonMainImplementation(libs.kotlinx.serializationJson)
    commonMainImplementation(libs.ktor.client.core)
    commonMainImplementation(libs.ktor.client.contentNegotiation)
    commonMainImplementation(libs.ktor.serialization.json)
    jvmAndAndroidMainImplementation(libs.ktor.client.okhttp)
    iosMainImplementation(libs.ktor.client.darwin)
}

compose.resources { packageOfResClass = "dev.mokveld.safari.community.resources" }
