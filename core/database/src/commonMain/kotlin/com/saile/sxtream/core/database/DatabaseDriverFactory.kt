package com.saile.sxtream.core.database

import app.cash.sqldelight.db.SqlDriver

expect class DatabaseDriverFactory {
    fun createDriver(): SqlDriver
}

fun createDatabase(driver: SqlDriver): SXtreamDatabase = SXtreamDatabase(driver)
