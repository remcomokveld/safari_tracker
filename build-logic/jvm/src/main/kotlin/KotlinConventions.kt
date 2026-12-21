import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.withType

fun Project.configureJvmTests(sourceSet: String) {
    dependencies.add("${sourceSet}Implementation", dependencies.platform(catalogLibrary("junit-bom")))
    dependencies.add("${sourceSet}Implementation", catalogLibrary("junit-jupiter"))
    dependencies.add("${sourceSet}Implementation", catalogLibrary("kotlinx-coroutineTest"))
    dependencies.add("${sourceSet}RuntimeOnly", catalogLibrary("junit-launcher"))
    tasks.withType<Test>().configureEach { useJUnitPlatform() }
}
