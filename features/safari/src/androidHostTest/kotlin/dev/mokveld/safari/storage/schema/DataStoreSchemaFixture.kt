package dev.mokveld.safari.storage.schema

import dev.mokveld.foundation.common.datastore.DataStoreProvider
import io.github.classgraph.ClassGraph
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty

/** Runs only for the Gradle schema generation task. */
class DataStoreSchemaFixture {
    @Test
    @EnabledIfSystemProperty(named = "safari.datastoreSchemaOutput", matches = ".+")
    fun generateSchemas() {
        val specs =
            ClassGraph()
                .enableClassInfo()
                .ignoreClassVisibility()
                .acceptPackages("dev.mokveld")
                .scan()
                .use { scan ->
                    scan
                        .getClassesImplementing(DataStoreProvider.Spec::class.java.name)
                        .filter { !it.isAbstract }
                        .mapNotNull { info ->
                            val type = info.loadClass()
                            val instance =
                                type.declaredFields.firstOrNull {
                                    it.name == "INSTANCE" && it.type == type
                                } ?: return@mapNotNull null
                            instance.isAccessible = true
                            instance.get(null) as DataStoreProvider.Spec<*>
                        }
                }
                .sortedBy { it.fileName }

        check(specs.isNotEmpty()) { "No DataStore spec objects found" }
        check(specs.map { it.fileName }.distinct().size == specs.size) {
            "DataStore file names must be unique"
        }
        val schemas = buildJsonObject {
            specs.forEach { spec ->
                // StoreSerializer writes serializer.nullable, including for nonnullable specs.
                put(
                    spec.fileName,
                    SchemaFactory.create(spec.serializer.descriptor, nullable = true),
                )
            }
        }
        val output = File(requireNotNull(System.getProperty("safari.datastoreSchemaOutput")))
        val directory = requireNotNull(output.parentFile)
        check(directory.mkdirs() || directory.isDirectory)
        output.writeText(prettyJson.encodeToString(schemas) + "\n")
    }

    private companion object {
        val prettyJson = Json { prettyPrint = true }
    }
}
