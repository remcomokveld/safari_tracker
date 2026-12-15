plugins {
    `kotlin-dsl`
}

dependencies {
    implementation(libs.android.gradlePlugin)
    implementation(libs.foojay.gradlePlugin)
    implementation(libs.metro.gradlePlugin)
    implementation(libs.ktfmt.gradlePlugin)

    implementation(libs.kotlin.composeGradlePlugin)
    implementation(libs.kotlin.powerAssertGradlePlugin)
    implementation(libs.kotlin.gradlePlugin)
    implementation(libs.kotlin.serializationGradlePlugin)

    implementation(libs.ksp.gradlePlugin)
}
