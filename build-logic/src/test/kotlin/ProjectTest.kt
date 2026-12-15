import com.google.common.truth.Truth.assertThat
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.RepeatedTest
import org.junit.jupiter.api.RepetitionInfo
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInfo
import org.junit.jupiter.api.io.TempDir
import java.io.File

class ProjectTest {

    @TempDir
    lateinit var projectDir: File

    @RepeatedTest(value = 2)
    fun name(repetitionInfo: RepetitionInfo) {
        val testProjectResourceDirectory = File(javaClass.classLoader.getResource("testProject").file)
        testProjectResourceDirectory.copyRecursively(projectDir)

        val result = GradleRunner.create()
            .withProjectDir(projectDir)
            .withTestKitDir(testKitDir)
            .withPluginClasspath()
            .withArguments(":app:assembleDebug", "--build-cache")
            .build()

        if (repetitionInfo.currentRepetition > 0) {
            assertThat(result.task(":assembleDebug")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
        } else {
            assertThat(result.task(":assembleDebug")?.outcome).isEqualTo(TaskOutcome.FROM_CACHE)
        }
    }

    companion object {
        @JvmStatic
        @TempDir
        lateinit var testKitDir: File
    }
}