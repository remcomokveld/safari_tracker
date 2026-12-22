import org.gradle.api.Project

open class ContractDependenciesExtension(val project: Project) {

    fun foundation(name: String) =
        with(project) {
            dependencies.add(
                "api",
                dependencies.project(mapOf("path" to ":foundation:$name-contract")),
            )
            dependencies.add(
                "testImplementation",
                dependencies.testFixtures(
                    dependencies.project(mapOf("path" to ":foundation:$name-contract")),
                ),
            )
        }

    fun feature(name: String) =
        with(project) {
            dependencies.add(
                "api",
                dependencies.project(mapOf("path" to ":features:$name-contract")),
            )
            dependencies.add(
                "testImplementation",
                dependencies.testFixtures(
                    dependencies.project(mapOf("path" to ":features:$name-contract")),
                ),
            )
        }
}
