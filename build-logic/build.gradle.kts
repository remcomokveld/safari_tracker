plugins {
    `kotlin-dsl`
}

tasks.withType<Test>().configureEach { useJUnitPlatform() }

tasks.test { systemProperty("conventions.repo", rootDir.parentFile.absolutePath) }

dependencies {
    testImplementation(gradleTestKit())
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
    implementation(project(":jvm"))
    implementation(libs.android.gradlePlugin)
    implementation(libs.compose.gradlePlugin)
    implementation(libs.sqldelight.gradlePlugin)
    implementation(libs.foojay.gradlePlugin)
    implementation(libs.metro.gradlePlugin)

    implementation(libs.kotlin.composeGradlePlugin)
    implementation(libs.kotlin.powerAssertGradlePlugin)
    implementation(libs.kotlin.gradlePlugin)
    implementation(libs.kotlin.serializationGradlePlugin)
}
