plugins {
    id("convention-multiplatform")
    id("convention-bundled-catalogue")
}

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
    source.set(layout.projectDirectory.file("src/jvmAndAndroidMain/resources/park-catalogue.json"))
    packageName.set("dev.mokveld.safari.community")
}
