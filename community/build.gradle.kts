import java.util.Base64

plugins { id("convention-multiplatform") }

kotlin { android { namespace = "dev.mokveld.safari.community" } }

dependencies {
    commonMainImplementation(libs.kotlinx.datetime)
    commonMainImplementation(libs.kotlinx.serializationJson)
    commonMainImplementation(libs.ktor.client.core)
    commonMainImplementation(libs.ktor.client.contentNegotiation)
    commonMainImplementation(libs.ktor.serialization.json)
    jvmAndAndroidMainImplementation(libs.ktor.client.okhttp)
    iosMainImplementation(libs.ktor.client.darwin)
}

// Embed the catalogue in the native binary before an app bundle is configured.
abstract class GenerateIosCatalogue : DefaultTask() {
    @get:InputFile abstract val catalogueFile: RegularFileProperty
    @get:OutputDirectory abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val encoded = Base64.getEncoder().encodeToString(catalogueFile.get().asFile.readBytes())
        val chunks = encoded.chunked(8000).joinToString(",\n") { "\"$it\"" }
        val output = outputDirectory.get().file("dev/mokveld/safari/community/BundledCatalogue.kt").asFile
        output.parentFile.mkdirs()
        output.writeText("""
            package dev.mokveld.safari.community

            import kotlin.io.encoding.Base64

            internal actual fun bundledCatalogueJson(): String =
                Base64.decode(listOf(
                    $chunks
                ).joinToString("")).decodeToString()
        """.trimIndent())
    }
}

val generateIosCatalogue = tasks.register<GenerateIosCatalogue>("generateIosCatalogue") {
    catalogueFile.set(layout.projectDirectory.file("src/jvmAndAndroidMain/resources/park-catalogue.json"))
    outputDirectory.set(layout.buildDirectory.dir("generated/catalogue/iosMain"))
}
kotlin.sourceSets.iosMain { kotlin.srcDir(generateIosCatalogue) }
