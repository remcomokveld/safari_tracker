plugins {
    id("convention-multiplatform")
    id("dev.zacsweers.metro")
}

dependencies {
    commonMainApi(project(":foundation:common-contract"))
    commonMainApi(libs.ktor.client.core)
    commonMainImplementation(libs.dna.dispatchers)
    androidMainImplementation(libs.sqldelight.androidDriver)
    androidMainImplementation(libs.ktor.client.okhttp)
    androidMainImplementation(libs.okhttp)
    jvmMainImplementation(libs.sqldelight.sqliteDriver)
    jvmMainImplementation(libs.ktor.client.okhttp)
    iosMainImplementation(libs.ktor.client.darwin)
    iosMainImplementation(libs.sqldelight.nativeDriver)
    iosMainImplementation(libs.datastore.core.okio)
}
