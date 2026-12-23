import org.gradle.api.Project
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.kotlin.dsl.register

abstract class BuildConfigurationConvention {
    abstract val packageName: Property<String>
    abstract val values: MapProperty<String, String>

    fun put(key: String, value: String) = values.put(key, value)
}

fun Project.stringValue(name: String): String =
    when (name) {
        "MAPTILER_API_KEY" -> mapTilerKey()
        "SAFARI_COMMUNITY_BASE_URL" -> communityEndpoint()
        "SAFARI_COMMUNITY_TESTER_TOKEN" -> communityTesterToken()
        else -> providers.gradleProperty(name).get()
    }

fun Project.configureKotlinBuildConfiguration() {
    val configuration =
        extensions.create("kmpBuildConfig", BuildConfigurationConvention::class.java)
    tasks.register<GenerateKotlinBuildConfiguration>("generateKotlinBuildConfiguration") {
        packageName.set(configuration.packageName)
        values.set(configuration.values)
        outputDirectory.set(layout.buildDirectory.dir("generated/build-configuration/kotlin"))
    }
}
