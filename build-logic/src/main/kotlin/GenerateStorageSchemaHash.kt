import java.security.MessageDigest
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

abstract class GenerateStorageSchemaHash : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val schemas: ConfigurableFileCollection

    @get:Internal abstract val projectDirectory: DirectoryProperty

    @get:Input abstract val packageName: Property<String>

    @get:OutputDirectory abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val root = projectDirectory.get().asFile
        val digest = MessageDigest.getInstance("SHA-256")
        schemas.files
            .sortedBy { it.relativeTo(root).invariantSeparatorsPath }
            .forEach { file ->
                val path = file.relativeTo(root).invariantSeparatorsPath.toByteArray(Charsets.UTF_8)
                val content = file.readBytes()
                for (part in listOf(path, content)) {
                    digest.update("${part.size}:".toByteArray(Charsets.UTF_8))
                    digest.update(part)
                }
            }
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        val name = packageName.get()
        val output =
            outputDirectory.get().asFile.resolve(name.replace('.', '/') + "/StorageSchema.kt")
        output.parentFile.mkdirs()
        output.writeText(
            "package $name\n\nobject StorageSchema {\n    const val HASH = \"$hash\"\n}\n",
        )
    }
}
