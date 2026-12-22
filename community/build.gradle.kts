plugins { id("convention-multiplatform") }

kotlin { android { namespace = "dev.mokveld.safari.community" } }

dependencies {
    commonMainImplementation(libs.kotlinx.datetime)
    commonMainImplementation(libs.kotlinx.serializationJson)
    commonMainImplementation(libs.ktor.client.core)
    commonMainImplementation(libs.ktor.client.contentNegotiation)
    commonMainImplementation(libs.ktor.serialization.json)
    jvmAndAndroidMainImplementation(libs.ktor.client.okhttp)
    iosMainImplementation(libs.ktor.client.darwin)
}

bundledCatalogue {
    from(
        layout.projectDirectory.file("src/jvmAndAndroidMain/resources/park-catalogue.json"),
        "dev.mokveld.safari.community",
    )
}
