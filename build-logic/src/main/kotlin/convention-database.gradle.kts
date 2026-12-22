plugins { id("app.cash.sqldelight") }

extensions.add("database", DatabaseConvention(sqldelight))
