import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.register

abstract class GenerateKotlinBuildConfiguration : DefaultTask() {
    @get:Input abstract val packageName: Property<String>
    @get:Input abstract val values: MapProperty<String, String>
    @get:OutputDirectory abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val name = packageName.get()
        val output =
            outputDirectory.get().asFile.resolve(name.replace('.', '/') + "/BuildConfiguration.kt")
        output.parentFile.mkdirs()
        output.writeText(
            buildString {
                append("package $name\n\ninternal object BuildConfiguration {\n")
                values.get().toSortedMap().forEach { (key, value) ->
                    require(key.matches(Regex("[a-zA-Z_][a-zA-Z0-9_]*")))
                    append("    const val $key = ")
                    append(value.kotlinStringLiteral())
                    append('\n')
                }
                append("}\n")
            },
        )
    }
}

private fun String.kotlinStringLiteral(): String = buildString {
    append('"')
    for (character in this@kotlinStringLiteral) {
        when (character) {
            '\\',
            '"',
            '$' -> {
                append('\\')
                append(character)
            }
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else ->
                if (character.code < 32) {
                    append("\\u")
                    append(character.code.toString(16).padStart(4, '0'))
                } else append(character)
        }
    }
    append('"')
}

fun Project.generateKotlinBuildConfiguration(packageName: String, values: Map<String, String>) =
    tasks.register<GenerateKotlinBuildConfiguration>("generateKotlinBuildConfiguration") {
        this.packageName.set(packageName)
        this.values.set(values)
        outputDirectory.set(layout.buildDirectory.dir("generated/build-configuration/kotlin"))
    }
