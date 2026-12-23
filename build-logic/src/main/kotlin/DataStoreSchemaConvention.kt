import org.gradle.api.Project
import org.gradle.api.tasks.Copy
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.named
import org.gradle.kotlin.dsl.register

class DataStoreSchemaConvention(private val project: Project) {
    fun fixture(className: String) =
        with(project) {
            val generatedSchema =
                layout.buildDirectory.file("generated/datastore-schema/datastore.json")
            val checkedInSchema = layout.projectDirectory.file("schemas/datastore.json")

            val generateDataStoreSchemas =
                tasks.register<Test>("generateDataStoreSchemas") {
                    val hostTest = tasks.named<Test>("testAndroidHostTest").get()
                    group = "verification"
                    description = "Generate JSON schemas from DataStore spec serializers."
                    testClassesDirs = hostTest.testClassesDirs
                    classpath = hostTest.classpath
                    javaLauncher.set(hostTest.javaLauncher)
                    useJUnitPlatform()
                    filter { includeTestsMatching(className) }
                    systemProperty(
                        "safari.datastoreSchemaOutput",
                        generatedSchema.get().asFile.absolutePath,
                    )
                    outputs.file(generatedSchema)
                }

            val checkDataStoreSchemas =
                tasks.register<CompareDataStoreSchemas>("checkDataStoreSchemas") {
                    group = "verification"
                    description = "Compare generated DataStore schemas with the checked in schema."
                    dependsOn(generateDataStoreSchemas)
                    generated.set(generatedSchema)
                    checkedIn.set(checkedInSchema)
                }

            tasks.register<Copy>("updateDataStoreSchemas") {
                group = "maintenance"
                description = "Update the checked in DataStore schema from the generated schema."
                dependsOn(generateDataStoreSchemas)
                from(generatedSchema)
                into(checkedInSchema.asFile.parentFile)
            }

            tasks.named("check") { dependsOn(checkDataStoreSchemas) }
            Unit
        }
}
