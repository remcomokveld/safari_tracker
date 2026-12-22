import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.provider.Provider

fun Project.androidXLibrary(name: String): Provider<MinimalExternalModuleDependency> =
    catalogLibrary(name, catalogName = "androidx")

fun Project.catalogLibrary(
    name: String,
    catalogName: String = "libs",
): Provider<MinimalExternalModuleDependency> {
    val catalogs = extensions.findByType(VersionCatalogsExtension::class.java)
    if (catalogs != null && catalogName in catalogs.catalogNames) {
        return catalogs.named(catalogName).findLibrary(name).get()
    }
    // Precompiled-plugin schema extraction uses a synthetic project without catalogues.
    // Real projects return Gradle's own dependency provider above, without capturing Project.
    return providers.provider { error("Required catalogue '$catalogName' is missing ($name)") }
}
