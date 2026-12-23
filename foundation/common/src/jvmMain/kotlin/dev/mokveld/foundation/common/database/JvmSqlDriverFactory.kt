package dev.mokveld.foundation.common.database

import app.cash.sqldelight.async.coroutines.awaitCreate
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.mokveld.foundation.common.datastore.JvmStorageDirectory
import dev.mokveld.foundation.common.datastore.StorageNamespace
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.runBlocking

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class JvmSqlDriverFactory(
    private val storage: JvmStorageDirectory,
    private val namespace: StorageNamespace,
) : SqlDriverFactory {
    override fun create(schema: SqlSchema<QueryResult.AsyncValue<Unit>>, name: String): SqlDriver {
        val directory = storage.directory().also { it.mkdirs() }
        val file = directory.resolve("${namespace.fileName(name)}.sqlite")
        val initialize = !file.exists()
        val driver = JdbcSqliteDriver("jdbc:sqlite:${file.absolutePath}")
        if (initialize) {
            try {
                runBlocking { schema.awaitCreate(driver) }
            } catch (failure: Throwable) {
                driver.close()
                file.delete()
                throw failure
            }
        }
        return driver
    }
}
