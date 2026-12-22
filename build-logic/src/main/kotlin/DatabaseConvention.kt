import app.cash.sqldelight.gradle.SqlDelightExtension
import org.gradle.api.Project

class DatabaseConvention(private val project: Project) {
    fun schema(name: String, packageName: String) {
        project.pluginManager.apply("app.cash.sqldelight")
        val extension = project.extensions.getByType(SqlDelightExtension::class.java)
        extension.databases.create(name) {
            this.packageName.set(packageName)
            generateAsync.set(true)
        }
    }
}
