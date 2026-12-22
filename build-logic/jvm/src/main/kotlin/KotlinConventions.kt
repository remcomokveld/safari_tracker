import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.gradle.jvm.toolchain.JavaToolchainService
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.withType

fun Project.configureJvmTests(sourceSet: String, runtimeVersion: Int? = null) {
    dependencies.add(
        "${sourceSet}Implementation",
        dependencies.platform(catalogLibrary("junit-bom")),
    )
    dependencies.add("${sourceSet}Implementation", catalogLibrary("junit-jupiter"))
    dependencies.add("${sourceSet}Implementation", catalogLibrary("kotlinx-coroutineTest"))
    dependencies.add("${sourceSet}RuntimeOnly", catalogLibrary("junit-launcher"))
    val launcher = runtimeVersion?.let { version ->
        extensions.getByType<JavaToolchainService>().launcherFor {
            languageVersion.set(JavaLanguageVersion.of(version))
        }
    }
    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
        launcher?.let { javaLauncher.set(it) }
    }
}
