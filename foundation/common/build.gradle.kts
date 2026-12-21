plugins {
    alias(libs.plugins.conventionModule)
}

contractDependencies {
    foundation("common")
}

dependencies {
    implementation(libs.okhttp)
    implementation(libs.sqldelight.androidDriver)
    testFixturesImplementation(libs.sqldelight.sqliteDriver)
    testFixturesImplementation(libs.dna.dispatchersTest)
}
