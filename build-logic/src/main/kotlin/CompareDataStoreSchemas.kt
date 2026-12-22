import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

abstract class CompareDataStoreSchemas : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val generated: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val checkedIn: RegularFileProperty

    @TaskAction
    fun compare() {
        if (generated.get().asFile.readText() != checkedIn.get().asFile.readText()) {
            throw GradleException(
                "DataStore schemas changed. Review ${generated.get().asFile} and run " +
                    "${path.substringBeforeLast(":")}:updateDataStoreSchemas to update the checked in schema.",
            )
        }
    }
}
