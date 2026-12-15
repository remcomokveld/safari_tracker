plugins {
    alias(libs.plugins.conventionModule)
}

contractDependencies {
    foundation("common")
}

dependencies {
    implementation(libs.okhttp)
}
