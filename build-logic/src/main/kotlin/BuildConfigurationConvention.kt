import org.gradle.api.Project
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.kotlin.dsl.register

abstract class BuildConfigurationConvention(private val project: Project) {
    abstract val packageName: Property<String>
    abstract val values: MapProperty<String, String>

    fun mapTilerKey() = values.put("mapTilerKey", project.mapTilerKey())

    fun communityEndpoint() = values.put("communityEndpoint", project.communityEndpoint())

    fun communityTesterToken() = values.put("communityTesterToken", project.communityTesterToken())
}

fun Project.configureKotlinBuildConfiguration() {
    val configuration =
        extensions.create("buildConfiguration", BuildConfigurationConvention::class.java, this)
    tasks.register<GenerateKotlinBuildConfiguration>("generateKotlinBuildConfiguration") {
        packageName.set(configuration.packageName)
        values.set(configuration.values)
        outputDirectory.set(layout.buildDirectory.dir("generated/build-configuration/kotlin"))
    }
}
