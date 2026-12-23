import org.gradle.api.Project
import org.gradle.api.attributes.Usage
import org.gradle.api.tasks.TaskProvider
import org.gradle.kotlin.dsl.register

const val STORAGE_SCHEMA_USAGE = "safari-storage-schema"

fun Project.registerStorageSchemaManifest(): TaskProvider<GenerateStorageSchemaManifest> {
    val projectPath = path
    return tasks.register<GenerateStorageSchemaManifest>("storageSchemaManifest") {
        modulePath.set(projectPath)
        projectDirectory.set(layout.projectDirectory)
        schemas.from(fileTree("schemas") { include("**/*.json") })
        schemas.from(fileTree("src") { include("**/*.sq") })
        outputFile.set(layout.buildDirectory.file("generated/storage-schema/manifest.txt"))
    }
}

fun Project.publishStorageSchema() {
    val manifest = registerStorageSchemaManifest()
    configurations.create("storageSchemaElements") {
        isCanBeConsumed = true
        isCanBeResolved = false
        attributes.attribute(
            Usage.USAGE_ATTRIBUTE,
            objects.named(Usage::class.java, STORAGE_SCHEMA_USAGE),
        )
        outgoing.artifact(manifest.flatMap { it.outputFile })
    }
}
