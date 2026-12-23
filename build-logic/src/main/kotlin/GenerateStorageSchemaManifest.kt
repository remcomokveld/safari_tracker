import java.security.MessageDigest
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

abstract class GenerateStorageSchemaManifest : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val schemas: ConfigurableFileCollection

    @get:Internal abstract val projectDirectory: DirectoryProperty
    @get:Input abstract val modulePath: Property<String>
    @get:OutputFile abstract val outputFile: RegularFileProperty

    @TaskAction
    fun generate() {
        val root = projectDirectory.get().asFile
        val digest = MessageDigest.getInstance("SHA-256")
        val files = schemas.files.sortedBy { it.relativeTo(root).invariantSeparatorsPath }
        files.forEach { file ->
            val path = file.relativeTo(root).invariantSeparatorsPath.toByteArray(Charsets.UTF_8)
            for (part in listOf(path, file.readBytes())) {
                digest.update("${part.size}:".toByteArray(Charsets.UTF_8))
                digest.update(part)
            }
        }
        val output = outputFile.get().asFile
        output.parentFile.mkdirs()
        output.writeText(
            if (files.isEmpty()) "" else "${modulePath.get()}\n${digest.digest().toHex()}\n",
        )
    }
}

internal fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
