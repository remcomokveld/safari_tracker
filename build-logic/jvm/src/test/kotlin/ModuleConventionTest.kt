import java.io.File
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ModuleConventionTest {
    @TempDir lateinit var directory: File

    @Test
    fun `validates projects with and without build scripts`() {
        File(directory, "settings.gradle.kts")
            .writeText(
                """
            plugins { id("convention-jvm-settings") }
            dependencyResolutionManagement {
                repositories { mavenCentral() }
                versionCatalogs { create("libs") { from(files("${System.getProperty("conventions.repo")}/gradle/libs.versions.toml")) } }
            }
            include("valid", "empty", "invalid")
            """
                    .trimIndent(),
            )
        for (name in listOf("valid", "empty", "invalid")) File(directory, name).mkdirs()
        File(directory, "valid/build.gradle.kts")
            .writeText(
                """plugins { id("convention-jvm") }""",
            )
        File(directory, "invalid/build.gradle.kts").writeText("plugins { java }")

        fun runner(vararg tasks: String) =
            GradleRunner.create()
                .withProjectDir(directory)
                .withPluginClasspath()
                .withArguments(*tasks, "--isolated-projects", "--stacktrace")

        val result = runner(":valid:checkModuleConvention", ":empty:checkModuleConvention").build()
        assertEquals(TaskOutcome.SUCCESS, result.task(":valid:checkModuleConvention")?.outcome)
        assertEquals(TaskOutcome.SUCCESS, result.task(":empty:checkModuleConvention")?.outcome)

        val failure = runner(":invalid:checkModuleConvention").buildAndFail()
        assertEquals(TaskOutcome.FAILED, failure.task(":invalid:checkModuleConvention")?.outcome)
        assertTrue(failure.output.contains("must declare exactly one convention plugin"))
    }
}
