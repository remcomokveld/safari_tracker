plugins { id("convention-multiplatform") }

kotlin { android { namespace = "dev.mokveld.safari.community" } }

multiplatformResources(packageName = "dev.mokveld.safari.community.resources")

dependencies {
    commonMainImplementation(libs.kotlinx.coroutinesCore)
    commonMainImplementation(libs.kotlinx.datetime)
    commonMainImplementation(libs.kotlinx.serializationJson)
    commonMainImplementation(libs.ktor.client.core)
    commonMainImplementation(libs.ktor.client.contentNegotiation)
    commonMainImplementation(libs.ktor.serialization.json)
    jvmAndAndroidMainImplementation(libs.ktor.client.okhttp)
    iosMainImplementation(libs.ktor.client.darwin)
}
