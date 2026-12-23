import org.gradle.api.Project
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.register
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

class StorageSchemaConvention(private val project: Project) {
    fun hash(packageName: String) {
        with(project) {
            val generate =
                tasks.register<GenerateStorageSchemaHash>("generateStorageSchemaHash") {
                    this.packageName.set(packageName)
                    projectDirectory.set(layout.projectDirectory)
                    schemas.from(layout.projectDirectory.file("schemas/datastore.json"))
                    schemas.from(fileTree("src") { include("**/*.sq") })
                    outputDirectory.set(
                        layout.buildDirectory.dir("generated/storage-schema/kotlin"),
                    )
                }
            extensions.getByType<KotlinMultiplatformExtension>().sourceSets.named("commonMain") {
                kotlin.srcDir(generate.flatMap { it.outputDirectory })
            }
        }
    }
}
