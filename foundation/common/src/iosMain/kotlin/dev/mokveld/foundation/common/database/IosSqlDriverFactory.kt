package dev.mokveld.foundation.common.database

import app.cash.sqldelight.async.coroutines.synchronous
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import dev.mokveld.foundation.common.datastore.StorageNamespace
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class IosSqlDriverFactory(private val namespace: StorageNamespace) : SqlDriverFactory {
    override fun create(schema: SqlSchema<QueryResult.AsyncValue<Unit>>, name: String): SqlDriver =
        NativeSqliteDriver(schema.synchronous(), "${namespace.fileName(name)}.sqlite")
}
