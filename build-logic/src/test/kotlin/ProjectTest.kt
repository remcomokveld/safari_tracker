import java.io.File
import java.util.Properties
import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ProjectTest {
    @TempDir lateinit var directory: File
    private val repository
        get() = File(System.getProperty("conventions.repo"))

    private fun fixture(build: String) {
        File(directory, "settings.gradle.kts")
            .writeText(
                """
            pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
            dependencyResolutionManagement {
                repositories { google(); mavenCentral() }
                versionCatalogs {
                    create("libs") { from(files("${repository.resolve("gradle/libs.versions.toml").invariantSeparatorsPath}")) }
                    create("androidx") { from("androidx.gradle:gradle-version-catalog:2026.12.00") }
                }
            }
            rootProject.name = "convention-test"
        """
                    .trimIndent(),
            )
        val localProperties = repository.resolve("local.properties")
        if (localProperties.isFile) {
            val properties = Properties().apply { localProperties.inputStream().use { load(it) } }
            properties.getProperty("sdk.dir")?.let { sdk ->
                File(directory, "local.properties").writeText("sdk.dir=$sdk")
            }
        }
        File(directory, "build.gradle.kts").writeText(build)
    }

    private fun runner(vararg arguments: String) =
        GradleRunner.create()
            .withProjectDir(directory)
            .withPluginClasspath()
            .withArguments(*arguments, "--console=plain", "--stacktrace")

    @Test
    fun `ABI override invalidates cached configuration and release policy remains intact`() {
        fixture(
            """
            plugins { id("convention-application") }
            android {
                namespace = "dev.mokveld.test.application"
                defaultConfig { manifestPlaceholders["communityNetworkSecurity"] = "@xml/community_network_security_strict" }
            }
            kmpBuildConfig.packageName.set("dev.mokveld.test.application")
            abstract class Inspect : DefaultTask() {
                @get:Input abstract val model: Property<String>
                @TaskAction fun inspect() { println("MODEL=" + model.get()) }
            }
            tasks.register<Inspect>("inspect") {
                model.set(listOf(
                    android.defaultConfig.ndk.abiFilters.sorted().joinToString(","),
                    android.buildTypes.getByName("release").isMinifyEnabled,
                    android.buildTypes.getByName("release").isShrinkResources,
                    (android.defaultConfig.manifestPlaceholders + android.buildTypes.getByName("release").manifestPlaceholders)["communityNetworkSecurity"]
                ).joinToString("|"))
            }
            """
                .trimIndent(),
        )
        assertTrue(
            runner("inspect", "--configuration-cache")
                .build()
                .output
                .contains("MODEL=|true|true|@xml/community_network_security_strict"),
        )
        assertTrue(
            runner("inspect", "--configuration-cache", "-Psafari.abi=arm64-v8a")
                .build()
                .output
                .contains("MODEL=arm64-v8a|true|true|@xml/community_network_security_strict"),
        )
        assertTrue(
            runner("inspect", "--configuration-cache", "-Psafari.abi=arm64-v8a")
                .build()
                .output
                .contains("Reusing configuration cache."),
        )
        assertTrue(
            runner("inspect", "-Psafari.abi=unknown")
                .buildAndFail()
                .output
                .contains("Unsupported safari.abi"),
        )
    }

    @Test
    fun `developer convention rejects remote HTTP but permits loopback`() {
        fixture(
            """
            plugins { id("convention-development-tools") }
            android { namespace = "dev.mokveld.test.tools" }
            kmpBuildConfig.packageName.set("dev.mokveld.test.tools")
            kmpBuildConfig.put("endpoint", stringValue(
                "SAFARI_COMMUNITY_BASE_URL", defaultValue = "https://example.com", secureUrl = true
            ))
            """
                .trimIndent(),
        )
        val rejected =
            runner("help", "-PSAFARI_COMMUNITY_BASE_URL=http://example.com").buildAndFail()
        assertTrue(
            rejected.output.contains("SAFARI_COMMUNITY_BASE_URL requires HTTPS"),
            rejected.output,
        )
        runner("help", "-PSAFARI_COMMUNITY_BASE_URL=http://127.0.0.1:8788").build()
    }
}
