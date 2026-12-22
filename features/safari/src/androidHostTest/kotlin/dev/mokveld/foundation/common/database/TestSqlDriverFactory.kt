package dev.mokveld.foundation.common.database

import app.cash.sqldelight.async.coroutines.awaitCreate
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.runBlocking

@Inject
@ContributesBinding(AppScope::class, replaces = [AndroidSqlDriverFactory::class])
class TestSqlDriverFactory : SqlDriverFactory {
    override fun create(schema: SqlSchema<QueryResult.AsyncValue<Unit>>, name: String): SqlDriver {
        return JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also {
            runBlocking { schema.awaitCreate(it) }
        }
    }
}
