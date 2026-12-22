import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

abstract class ModuleConventionCheck : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val buildScript: RegularFileProperty

    @TaskAction
    fun checkConvention() {
        val script = buildScript.get().asFile
        val block = Regex("""plugins\s*\{([^}]*)}""").find(script.readText())?.groupValues?.get(1)
        val convention = Regex("""\s*id\("convention-[^"]+"\)\s*""")
        if (block == null || !convention.matches(block)) {
            throw GradleException("${script.name} must declare exactly one convention plugin")
        }
    }
}

/** Register once even when a role composes several conventions. */
fun Project.registerModuleConventionCheck() {
    if (tasks.names.contains("checkModuleConvention")) return
    val validation =
        tasks.register("checkModuleConvention", ModuleConventionCheck::class.java) {
            group = "verification"
            description = "Check that this module declares one convention plugin."
            buildScript.set(buildFile)
        }
    tasks.matching { it.name == "check" }.configureEach { dependsOn(validation) }
}
