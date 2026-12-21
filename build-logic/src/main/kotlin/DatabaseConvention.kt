import app.cash.sqldelight.gradle.SqlDelightExtension

class DatabaseConvention(private val extension: SqlDelightExtension) {
    fun schema(name: String, packageName: String) {
        extension.databases.create(name) {
            this.packageName.set(packageName)
            generateAsync.set(true)
        }
    }
}
