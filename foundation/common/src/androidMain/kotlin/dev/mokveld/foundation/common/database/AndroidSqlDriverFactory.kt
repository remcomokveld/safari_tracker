package dev.mokveld.foundation.common.database

import android.app.Application
import app.cash.sqldelight.async.coroutines.synchronous
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class AndroidSqlDriverFactory(
    private val application: Application,
) : SqlDriverFactory {
    override fun create(schema: SqlSchema<QueryResult.AsyncValue<Unit>>, name: String): SqlDriver {
        return AndroidSqliteDriver(
            schema.synchronous(),
            application,
            "$name.sqlite",
        )
    }
}
