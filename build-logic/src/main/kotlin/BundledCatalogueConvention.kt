import org.gradle.api.Project
import org.gradle.api.file.RegularFile
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import javax.inject.Inject
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import java.util.Base64

open class BundledCatalogueConvention @Inject constructor(private val project: Project) {
    fun from(source: RegularFile, packageName: String) {
        val generate = project.tasks.register("generateIosCatalogue", GenerateIosCatalogue::class.java) {
            this.source.set(source)
            this.packageName.set(packageName)
            outputDirectory.set(project.layout.buildDirectory.dir("generated/catalogue/iosMain"))
        }
        project.extensions.getByType(KotlinMultiplatformExtension::class.java)
            .sourceSets.named("iosMain") { kotlin.srcDir(generate) }
    }
}

abstract class GenerateIosCatalogue : DefaultTask() {
    @get:InputFile abstract val source: RegularFileProperty
    @get:Input abstract val packageName: Property<String>
    @get:OutputDirectory abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val encoded = Base64.getEncoder().encodeToString(source.get().asFile.readBytes())
        val chunks = encoded.chunked(8000).joinToString(",\n") { "\"$it\"" }
        val targetPackage = packageName.get()
        val output = outputDirectory.get()
            .file("${targetPackage.replace('.', '/')}/BundledCatalogue.kt").asFile
        output.parentFile.mkdirs()
        output.writeText("""
            package $targetPackage

            import kotlin.io.encoding.Base64

            internal actual fun bundledCatalogueJson(): String =
                Base64.decode(listOf(
                    $chunks
                ).joinToString("")).decodeToString()
        """.trimIndent())
    }
}
