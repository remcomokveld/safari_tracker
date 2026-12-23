import org.gradle.api.Project
import org.gradle.api.attributes.Usage
import org.gradle.api.initialization.ProjectDescriptor
import org.gradle.api.initialization.Settings
import org.gradle.api.tasks.TaskProvider
import org.gradle.kotlin.dsl.register

open class StorageSchemaConvention(private val settings: Settings) {
    fun application(applicationPath: String) {
        fun descendants(project: ProjectDescriptor): List<String> =
            project.children.flatMap { listOf(it.path) + descendants(it) }

        val paths = descendants(settings.rootProject)
        require(applicationPath in paths)
        settings.gradle.lifecycle.beforeProject {
            if (path in paths) {
                val manifest = registerStorageSchemaPublication()
                if (path == applicationPath) {
                    val incoming =
                        configurations.create("storageSchemas") {
                            isCanBeConsumed = false
                            isCanBeResolved = true
                            attributes.attribute(
                                Usage.USAGE_ATTRIBUTE,
                                objects.named(Usage::class.java, STORAGE_SCHEMA_USAGE),
                            )
                        }
                    paths
                        .filter { it != applicationPath }
                        .forEach { module ->
                            dependencies.add(
                                incoming.name,
                                dependencies.project(mapOf("path" to module)),
                            )
                        }
                    tasks.register<GenerateStorageSchemaHash>("generateStorageSchemaHash") {
                        schemas.from(incoming, manifest.flatMap { it.outputFile })
                        packageName.set("dev.mokveld.safari.storage")
                        outputDirectory.set(
                            layout.buildDirectory.dir("generated/storage-schema/kotlin"),
                        )
                    }
                }
            }
        }
    }
}

private const val STORAGE_SCHEMA_USAGE = "safari-storage-schema"

private fun Project.registerStorageSchemaPublication():
    TaskProvider<GenerateStorageSchemaManifest> {
    val projectPath = path
    val manifest =
        tasks.register<GenerateStorageSchemaManifest>("storageSchemaManifest") {
            modulePath.set(projectPath)
            projectDirectory.set(layout.projectDirectory)
            schemas.from(fileTree("schemas") { include("**/*.json") })
            schemas.from(fileTree("src") { include("**/*.sq") })
            outputFile.set(layout.buildDirectory.file("generated/storage-schema/manifest.txt"))
        }
    configurations.create("storageSchemaElements") {
        isCanBeConsumed = true
        isCanBeResolved = false
        attributes.attribute(
            Usage.USAGE_ATTRIBUTE,
            objects.named(Usage::class.java, STORAGE_SCHEMA_USAGE),
        )
        outgoing.artifact(manifest.flatMap { it.outputFile })
    }
    return manifest
}
