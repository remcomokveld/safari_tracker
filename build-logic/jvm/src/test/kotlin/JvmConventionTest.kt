import java.io.File
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class JvmConventionTest {
    @TempDir lateinit var directory: File

    private fun fixture(build: String) {
        val catalog = File(System.getProperty("conventions.repo"), "gradle/libs.versions.toml")
        File(directory, "settings.gradle.kts")
            .writeText(
                """
            dependencyResolutionManagement {
                repositories { mavenCentral() }
                versionCatalogs { create("libs") { from(files("${catalog.invariantSeparatorsPath}")) } }
            }
            rootProject.name = "fixture"
        """
                    .trimIndent(),
            )
        File(directory, "build.gradle.kts").writeText(build)
    }

    private fun write(path: String, text: String) =
        File(directory, path).apply {
            parentFile.mkdirs()
            writeText(text)
        }

    private fun runner(vararg arguments: String) =
        GradleRunner.create()
            .withProjectDir(directory)
            .withPluginClasspath()
            .withEnvironment(
                System.getenv().filterKeys { it !in setOf("ANDROID_HOME", "ANDROID_SDK_ROOT") },
            )
            .withArguments(*arguments, "--console=plain", "--stacktrace", "--configuration-cache")

    @Test
    fun `JVM application builds tests and packages without Android tooling`() {
        fixture(
            """
            plugins { id("convention-jvm-application") }
            application { mainClass.set("MainKt") }
            """
                .trimIndent(),
        )
        write("src/main/kotlin/Main.kt", "fun main() = println(\"ready\")")
        write(
            "src/test/kotlin/ExampleTest.kt",
            "class ExampleTest { @org.junit.jupiter.api.Test fun works() { org.junit.jupiter.api.Assertions.assertTrue(true) } }",
        )
        val first = runner("test", "installDist").build()
        assertEquals(TaskOutcome.SUCCESS, first.task(":test")?.outcome)
        assertTrue(File(directory, "build/install/fixture/bin/fixture").isFile)
        val bytes = File(directory, "build/classes/kotlin/main/MainKt.class").readBytes()
        assertEquals(61, ((bytes[6].toInt() and 255) shl 8) or (bytes[7].toInt() and 255))
        assertTrue(
            runner("test", "installDist").build().output.contains("Reusing configuration cache."),
        )
    }

    @Test
    fun `JVM multiplatform convention compiles common and JVM Android shared sources`() {
        fixture("plugins { id(\"convention-multiplatform-jvm\") }")
        write("src/commonMain/kotlin/Value.kt", "expect fun value(): Int")
        write("src/jvmAndAndroidMain/kotlin/Value.kt", "actual fun value(): Int = 7")
        write(
            "src/jvmTest/kotlin/ValueTest.kt",
            "class ValueTest { @org.junit.jupiter.api.Test fun shared() { org.junit.jupiter.api.Assertions.assertEquals(7, value()); org.junit.jupiter.api.Assertions.assertEquals(21, Runtime.version().feature()) } }",
        )
        assertEquals(TaskOutcome.SUCCESS, runner("jvmTest").build().task(":jvmTest")?.outcome)
    }
}
