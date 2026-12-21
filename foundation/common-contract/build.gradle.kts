plugins {
    id("convention-multiplatform")
    id("dev.zacsweers.metro")
}

dependencies {
    commonMainApi(androidx.datastore.datastorePreferences)
    commonMainApi(libs.sqldelight.runtime)
    commonMainApi(libs.sqldelight.coroutines)
    commonMainApi(libs.sqldelight.async)
    commonMainApi(libs.kotlinx.serializationJson)
}
