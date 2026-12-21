package dev.mokveld.foundation.common.database

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema

fun interface SqlDriverFactory {
    fun create(schema: SqlSchema<QueryResult.AsyncValue<Unit>>, name: String): SqlDriver
}
