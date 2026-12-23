import java.security.MessageDigest
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

abstract class GenerateStorageSchemaHash : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val schemas: ConfigurableFileCollection

    @get:Input abstract val packageName: Property<String>
    @get:OutputDirectory abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val digest = MessageDigest.getInstance("SHA-256")
        schemas.files
            .map { it.readText() }
            .filter { it.isNotEmpty() }
            .sorted()
            .forEach {
                val bytes = it.toByteArray(Charsets.UTF_8)
                digest.update("${bytes.size}:".toByteArray(Charsets.UTF_8))
                digest.update(bytes)
            }
        val hash = digest.digest().toHex()
        val name = packageName.get()
        val output =
            outputDirectory.get().asFile.resolve(name.replace('.', '/') + "/StorageSchema.java")
        output.parentFile.mkdirs()
        output.writeText(
            "package $name;\n\npublic final class StorageSchema {\n" +
                "    public static final String HASH = \"$hash\";\n" +
                "    private StorageSchema() {}\n}\n",
        )
    }
}
