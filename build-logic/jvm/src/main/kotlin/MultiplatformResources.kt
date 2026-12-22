import org.gradle.api.Project
import org.jetbrains.compose.ComposeExtension
import org.jetbrains.compose.resources.ResourcesExtension

fun Project.multiplatformResources(packageName: String) {
    pluginManager.apply("org.jetbrains.compose")
    pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
    extensions
        .getByType(ComposeExtension::class.java)
        .extensions
        .getByType(ResourcesExtension::class.java)
        .packageOfResClass = packageName
    dependencies.add("commonMainImplementation", catalogLibrary("compose-runtime"))
    dependencies.add("commonMainImplementation", catalogLibrary("compose-resources"))
}
