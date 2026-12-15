import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.getByType

fun Project.androidXLibrary(name: String): MinimalExternalModuleDependency =
    catalogLibrary(name, catalogName = "androidx")

fun Project.catalogLibrary(
    name: String,
    catalogName: String = "libs"
): MinimalExternalModuleDependency {
    val androidxCatalog =
        rootProject.extensions.getByType<VersionCatalogsExtension>().named(catalogName)
    return androidxCatalog.findLibrary(name).get().get()
}
