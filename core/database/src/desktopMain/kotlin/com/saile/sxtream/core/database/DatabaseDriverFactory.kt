package com.saile.sxtream.core.database

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.io.File

actual class DatabaseDriverFactory(private val dbPath: String? = null) {
    actual fun createDriver(): SqlDriver {
        val url = if (dbPath.isNullOrBlank()) {
            JdbcSqliteDriver.IN_MEMORY
        } else {
            File(dbPath).parentFile?.mkdirs()
            "jdbc:sqlite:$dbPath"
        }
        val driver = JdbcSqliteDriver(url)
        SXtreamDatabase.Schema.create(driver)
        return driver
    }
}
