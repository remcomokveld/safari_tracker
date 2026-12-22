import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.initialization.Settings
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

abstract class ModuleConventionCheck : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val buildScript: ConfigurableFileCollection

    @TaskAction
    fun checkConvention() {
        val script = buildScript.singleFile
        if (!script.exists()) return
        val block = Regex("""plugins\s*\{([^}]*)}""").find(script.readText())?.groupValues?.get(1)
        val convention = Regex("""\s*id\("convention-[^"]+"\)\s*""")
        if (block == null || !convention.matches(block)) {
            throw GradleException("${script.name} must declare exactly one convention plugin")
        }
    }
}

fun Project.registerModuleConventionCheck() {
    val validation =
        tasks.register("checkModuleConvention", ModuleConventionCheck::class.java) {
            group = "verification"
            description = "Check that this module declares one convention plugin."
            buildScript.from(buildFile)
        }
    tasks.matching { it.name == "check" }.configureEach { dependsOn(validation) }
}

fun Settings.registerModuleConventionChecks() {
    gradle.lifecycle.beforeProject { registerModuleConventionCheck() }
}
