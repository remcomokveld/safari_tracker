plugins { id("convention-jvm-application") }

application { mainClass.set("dev.mokveld.safari.server.CommunityServerKt") }

dependencies {
    implementation(project(":community"))
    implementation(libs.ktor.server.auth)
    implementation(libs.ktor.server.rateLimit)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.contentNegotiation)
    implementation(libs.ktor.serialization.json)
    implementation(libs.sqlite.jdbc)
    testImplementation(libs.ktor.server.testHost)
    testImplementation(libs.kotlinx.serializationJson)
}
