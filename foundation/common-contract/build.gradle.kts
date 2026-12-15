plugins {
    alias(libs.plugins.conventionModule)
}

dependencies {
    api(androidx.datastore.datastorePreferences)
    api(libs.sqldelight.runtime)
    api(libs.sqldelight.androidDriver)
    api(libs.sqldelight.coroutines)
    api(libs.sqldelight.async)
    testFixturesImplementation(libs.sqldelight.sqliteDriver)
    testFixturesImplementation(libs.dna.dispatchersTest)
    testFixturesImplementation(project(":foundation:common"))
}
