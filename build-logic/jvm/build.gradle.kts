plugins {
    `kotlin-dsl`
}

tasks.withType<Test>().configureEach { useJUnitPlatform() }

tasks.test { systemProperty("conventions.repo", projectDir.resolve("../..").canonicalPath) }

dependencies {
    testImplementation(gradleTestKit())
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
    implementation(libs.compose.gradlePlugin)
    implementation(libs.kotlin.composeGradlePlugin)
    implementation(libs.kotlin.gradlePlugin)
    implementation(libs.kotlin.serializationGradlePlugin)
    implementation(libs.ktfmt.gradlePlugin)
}
