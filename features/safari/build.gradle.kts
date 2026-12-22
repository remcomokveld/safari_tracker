plugins {
    id("convention-feature")
    id("convention-database")
    id("convention-datastore-schema")
}

database { schema("SafariDatabase", packageName = "dev.mokveld.safari.data.local") }

dependencies {
    commonMainApi(project(":community"))
    commonMainApi(project(":foundation:common-contract"))
    commonMainImplementation(libs.sqldelight.coroutines)
    commonMainImplementation(libs.sqldelight.async)
    jvmAndAndroidMainImplementation(libs.kotlinx.serializationJson)
    jvmAndAndroidMainImplementation(libs.dna.dispatchers)
    androidMainImplementation(androidx.work.workRuntime)
    androidMainImplementation(androidx.activity.activityCompose)
    androidMainImplementation(androidx.lifecycle.lifecycleProcess)
    androidMainImplementation(androidx.lifecycle.lifecycleService)
    androidMainImplementation(androidx.core.core)
    androidMainImplementation(libs.logcat)
    androidMainImplementation(libs.maplibre.compose)
    androidMainImplementation(libs.maptiler.sdk)
    androidMainImplementation(libs.play.services.location)
    androidMainImplementation(libs.kotlinx.coroutines.play.services)
    jvmTestImplementation(project(":server"))
    jvmTestImplementation(libs.sqldelight.sqliteDriver)
    androidHostTestImplementation(project(":server"))
    androidHostTestImplementation(project(":foundation:common"))
    androidHostTestImplementation(libs.sqldelight.sqliteDriver)
    androidHostTestImplementation(libs.classgraph)
}
