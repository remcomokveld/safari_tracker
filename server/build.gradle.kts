plugins {
    kotlin("jvm")
    application
}

kotlin { jvmToolchain(17) }
application { mainClass.set("dev.mokveld.safari.server.CommunityServerKt") }

dependencies {
    implementation(project(":community"))
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.contentNegotiation)
    implementation(libs.ktor.serialization.json)
    implementation(libs.sqlite.jdbc)
    testImplementation(libs.ktor.server.testHost)
    testImplementation(libs.kotlinx.serializationJson)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.test {
    useJUnitPlatform()
    systemProperty("safari.catalog", rootProject.file("features/safari/src/main/assets/animals.json").absolutePath)
}
