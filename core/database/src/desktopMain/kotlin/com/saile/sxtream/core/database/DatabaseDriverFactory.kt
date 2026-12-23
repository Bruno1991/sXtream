package com.saile.sxtream.core.database

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.io.File

actual class DatabaseDriverFactory(private val dbPath: String? = null) {
    actual fun createDriver(): SqlDriver {
        if (dbPath.isNullOrBlank()) {
            return JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { SXtreamDatabase.Schema.create(it) }
        }
        File(dbPath).parentFile?.mkdirs()
        val driver = JdbcSqliteDriver("jdbc:sqlite:$dbPath")
        driver.execute(null, "PRAGMA journal_mode=WAL", 0)
        driver.execute(null, "PRAGMA busy_timeout=5000", 0)
        prepareSchema(driver)
        return driver
    }

    /**
     * Cria ou migra o esquema conforme `PRAGMA user_version`, como o driver Android faz.
     * Bancos da 1.0.x têm as tabelas mas `user_version = 0`: nesse caso só grava a versão.
     */
    private fun prepareSchema(driver: SqlDriver) {
        val schema = SXtreamDatabase.Schema
        val current = driver.queryLong("PRAGMA user_version")
        when {
            current == 0L -> {
                val hasTables = driver.queryLong(
                    "SELECT count(*) FROM sqlite_master WHERE type = 'table' AND name = 'category_entity'",
                ) > 0L
                if (!hasTables) schema.create(driver)
                driver.execute(null, "PRAGMA user_version = ${schema.version}", 0)
            }
            current < schema.version -> {
                schema.migrate(driver, current, schema.version)
                driver.execute(null, "PRAGMA user_version = ${schema.version}", 0)
            }
        }
    }

    private fun SqlDriver.queryLong(sql: String): Long =
        executeQuery(
            identifier = null,
            sql = sql,
            mapper = { cursor -> QueryResult.Value(if (cursor.next().value) cursor.getLong(0) ?: 0L else 0L) },
            parameters = 0,
        ).value
}
